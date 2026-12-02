import type { GeoPoint } from '@web/api/trips'

/**
 * Pruebas de recogida y entrega pendientes de enviar (E11-3 sin conexión).
 *
 * Toda prueba pasa por aquí: se guarda en el móvil (IndexedDB, con las fotos y la firma) y se
 * intenta enviar en el acto. Si no hay cobertura se queda guardada y se reintenta al recuperarla,
 * en el orden en que se registraron (la recogida antes que la entrega). Cada prueba lleva un
 * identificador (`id`, que viaja como `clientRequestId`) para que el servidor no la registre dos
 * veces si un envío llega pero se corta la respuesta.
 */
export interface QueuedProof {
  /** Identificador generado en el móvil; es el `clientRequestId` de la API. */
  id: string
  orgId: string
  bookingId: string
  tripId: string
  /** Parada de la recogida o la entrega: la app la da por hecha mientras no se envía. */
  stopId: string
  stage: 'pickup' | 'dropoff'
  /** Cuándo la registró el conductor (ISO 8601). */
  recordedAt: string
  photos: Blob[]
  signature: Blob | null
  receiverName: string
  remarks: string
  location: GeoPoint | null
  trackingConsent: boolean
  /** `rejected`: la API la rechazó (p. ej. ya estaba registrada por otra vía) y no se reintenta. */
  state: 'pending' | 'rejected'
  error?: string
}

/** Dónde se guardan las pruebas pendientes. */
export interface ProofStore {
  all(): Promise<QueuedProof[]>
  put(proof: QueuedProof): Promise<void>
  remove(id: string): Promise<void>
}

export type SendProof = (proof: QueuedProof) => Promise<unknown>

/** Resultado de registrar una prueba: enviada, guardada para más tarde o rechazada por la API. */
export type AddResult =
  { kind: 'sent' } | { kind: 'queued' } | { kind: 'rejected'; message: string }

/**
 * ¿Merece la pena reintentar? Sin respuesta (sin cobertura), sesión caducada (`401`, se reintenta
 * tras volver a entrar), tiempo agotado, demasiadas peticiones o error del servidor: sí. El resto
 * de errores de la API (`4xx`) son de negocio y repetir no los arregla.
 */
export function isRetryable(error: unknown): boolean {
  const status = (error as { status?: unknown } | null)?.status
  if (typeof status !== 'number') return true
  return status === 401 || status === 408 || status === 429 || status >= 500
}

const byRecordedAt = (a: QueuedProof, b: QueuedProof) => a.recordedAt.localeCompare(b.recordedAt)

export class ProofOutbox {
  private cache: QueuedProof[] = []
  private running: Promise<void> = Promise.resolve()

  constructor(
    private readonly store: ProofStore,
    private readonly send: SendProof,
    private readonly onChange: (items: QueuedProof[]) => void = () => {},
  ) {}

  /** Pruebas guardadas (pendientes y rechazadas), de la más antigua a la más reciente. */
  get items(): QueuedProof[] {
    return this.cache
  }

  get pendingCount(): number {
    return this.cache.filter((p) => p.state === 'pending').length
  }

  /** Lee lo que quedó guardado (p. ej. tras cerrar la app sin cobertura). */
  async load(): Promise<void> {
    await this.refresh()
  }

  /**
   * Guarda la prueba y la intenta enviar. Si la API la rechaza en el acto, no se queda guardada:
   * el conductor sigue delante del formulario y puede corregirla.
   */
  async add(proof: Omit<QueuedProof, 'state' | 'error'>): Promise<AddResult> {
    await this.store.put({ ...proof, state: 'pending' })
    await this.refresh()
    await this.flush()
    const saved = this.cache.find((p) => p.id === proof.id)
    if (!saved) return { kind: 'sent' }
    if (saved.state === 'rejected') {
      await this.discard(saved.id)
      return { kind: 'rejected', message: saved.error ?? 'No se pudo registrar.' }
    }
    return { kind: 'queued' }
  }

  /** Envía las pendientes en orden; para en el primer fallo de red y lo deja para más tarde. */
  flush(): Promise<void> {
    this.running = this.running.then(() => this.sendPending())
    return this.running
  }

  /** Quita una prueba de la cola (el conductor descarta una rechazada). */
  async discard(id: string): Promise<void> {
    await this.store.remove(id)
    await this.refresh()
  }

  private async sendPending(): Promise<void> {
    const pending = (await this.store.all()).filter((p) => p.state === 'pending').sort(byRecordedAt)
    try {
      for (const proof of pending) {
        try {
          await this.send(proof)
          await this.store.remove(proof.id)
        } catch (error) {
          if (isRetryable(error)) return
          await this.store.put({
            ...proof,
            state: 'rejected',
            error: error instanceof Error ? error.message : String(error),
          })
        }
      }
    } finally {
      await this.refresh()
    }
  }

  private async refresh(): Promise<void> {
    this.cache = (await this.store.all()).sort(byRecordedAt)
    this.onChange(this.cache)
  }
}

/** Almacén en memoria (tests y navegadores sin IndexedDB: se pierde al cerrar la app). */
export function memoryProofStore(): ProofStore {
  const items = new Map<string, QueuedProof>()
  return {
    all: async () => [...items.values()],
    put: async (proof) => void items.set(proof.id, proof),
    remove: async (id) => void items.delete(id),
  }
}

const DB_NAME = 'juncan-offline'
const STORE = 'proofs'

/** Almacén en IndexedDB del WebView: guarda las fotos y la firma como `Blob` y sobrevive al cierre. */
export function indexedDbProofStore(): ProofStore {
  let db: Promise<IDBDatabase> | null = null
  const open = () =>
    (db ??= new Promise<IDBDatabase>((resolve, reject) => {
      const request = indexedDB.open(DB_NAME, 1)
      request.onupgradeneeded = () => request.result.createObjectStore(STORE, { keyPath: 'id' })
      request.onsuccess = () => resolve(request.result)
      request.onerror = () => {
        db = null
        reject(request.error ?? new Error('No se pudo abrir el almacenamiento del móvil'))
      }
    }))
  async function run<T>(mode: IDBTransactionMode, action: (s: IDBObjectStore) => IDBRequest<T>) {
    const tx = (await open()).transaction(STORE, mode)
    const request = action(tx.objectStore(STORE))
    return new Promise<T>((resolve, reject) => {
      tx.oncomplete = () => resolve(request.result)
      tx.onerror = () => reject(tx.error ?? request.error)
      tx.onabort = () => reject(tx.error ?? new Error('Operación cancelada'))
    })
  }
  return {
    all: () => run('readonly', (s) => s.getAll() as IDBRequest<QueuedProof[]>),
    put: async (proof) => void (await run('readwrite', (s) => s.put(proof))),
    remove: async (id) => void (await run('readwrite', (s) => s.delete(id))),
  }
}

/** Almacén por defecto: IndexedDB si existe; si no, en memoria. */
export function defaultProofStore(): ProofStore {
  return typeof indexedDB === 'undefined' ? memoryProofStore() : indexedDbProofStore()
}
