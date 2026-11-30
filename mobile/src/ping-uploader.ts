import type { TrackingPing } from '@web/api/bookings'
import type { LocationPing } from '@/native/location-ping'

/** Máximo de posiciones pendientes: unas 8 h sin cobertura a una posición por minuto. */
const MAX_PENDING = 500

/**
 * Acumula las posiciones del GPS y las manda por lotes (E11-2). Si no hay cobertura, las guarda
 * y lo vuelve a intentar en el siguiente envío; el backend ignora las repetidas. Si la API dice
 * que ya no hay seguimiento activo (`422`, p. ej. tras la entrega), avisa con `onEnded`.
 */
export class PingUploader {
  private pending: TrackingPing[] = []
  private sending = false

  constructor(
    private readonly send: (pings: TrackingPing[]) => Promise<unknown>,
    private readonly onEnded: () => void,
    private readonly batchSize = 10,
  ) {}

  get size(): number {
    return this.pending.length
  }

  add(ping: LocationPing): Promise<void> {
    this.pending.push({
      recordedAt: ping.recordedAt,
      location: { lat: ping.latitude, lon: ping.longitude },
      speedKmh: ping.speedKmh,
      accuracyM: ping.accuracyM,
    })
    if (this.pending.length > MAX_PENDING) this.pending.splice(0, this.pending.length - MAX_PENDING)
    return this.pending.length >= this.batchSize ? this.flush() : Promise.resolve()
  }

  /** Manda lo pendiente. Los errores de red se callan: se reintenta en el siguiente envío. */
  async flush(): Promise<void> {
    if (this.sending || !this.pending.length) return
    this.sending = true
    const batch = this.pending.slice()
    try {
      await this.send(batch)
      this.pending.splice(0, batch.length)
    } catch (error) {
      if ((error as { status?: number }).status === 422) {
        this.pending = []
        this.onEnded()
      }
    } finally {
      this.sending = false
    }
  }
}
