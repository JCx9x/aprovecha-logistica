import { ref } from 'vue'
import { App } from '@capacitor/app'
import { recordDropoff, recordPickup, type ProofInput } from '@web/api/bookings'
import { defaultProofStore, ProofOutbox, type QueuedProof } from './proof-outbox'

/** Pruebas guardadas en el móvil (pendientes o rechazadas), para enseñarlas en pantalla. */
export const queuedProofs = ref<QueuedProof[]>([])

/** Envía una prueba guardada a la API con su identificador y la hora a la que se registró. */
export function sendQueuedProof(proof: QueuedProof) {
  const input: ProofInput = {
    photos: proof.photos,
    signature: proof.signature,
    receiverName: proof.receiverName,
    remarks: proof.remarks,
    location: proof.location,
    trackingConsent: proof.trackingConsent,
    clientRequestId: proof.id,
    recordedAt: proof.recordedAt,
  }
  return proof.stage === 'pickup'
    ? recordPickup(proof.orgId, proof.bookingId, input)
    : recordDropoff(proof.orgId, proof.bookingId, input)
}

export const proofOutbox = new ProofOutbox(defaultProofStore(), sendQueuedProof, (items) => {
  queuedProofs.value = items
})

/** Cada cuánto se reintenta mientras quede algo pendiente, por si no llega el aviso de conexión. */
const RETRY_MS = 60_000
let started: Promise<void> | null = null

/**
 * Carga lo que quedó guardado y lo envía al recuperar la cobertura: al volver la conexión, al
 * volver la app a primer plano y, por si acaso, cada minuto mientras quede algo pendiente.
 */
export function startProofSync(): Promise<void> {
  started ??= (async () => {
    const flush = () => void proofOutbox.flush()
    window.addEventListener('online', flush)
    void App.addListener('resume', flush).catch(() => {})
    setInterval(() => {
      if (proofOutbox.pendingCount) flush()
    }, RETRY_MS)
    await proofOutbox.load().catch(() => {})
    await proofOutbox.flush().catch(() => {})
  })()
  return started
}

/** Identificador de una prueba nueva. */
export function newProofId(): string {
  return crypto.randomUUID()
}
