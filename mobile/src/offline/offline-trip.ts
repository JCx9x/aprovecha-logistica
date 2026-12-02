import type { Trip } from '@web/api/trips'
import type { QueuedProof } from './proof-outbox'

/**
 * El viaje tal y como lo ve el conductor sin cobertura: las paradas con una prueba pendiente de
 * enviar se dan por hechas (a la hora en que se registró), para que la app pase a la siguiente.
 */
export function withQueuedProofs(trip: Trip, proofs: QueuedProof[]): Trip {
  const done = new Map(
    proofs
      .filter((p) => p.state === 'pending' && p.tripId === trip.id)
      .map((p) => [p.stopId, p.recordedAt]),
  )
  if (!done.size) return trip
  return {
    ...trip,
    stops: trip.stops.map((s) =>
      !s.arrivedAt && done.has(s.id) ? { ...s, arrivedAt: done.get(s.id)! } : s,
    ),
  }
}

const key = (orgId: string) => `juncan.lastTrip.${orgId}`

/** Guarda el último viaje cargado para poder enseñarlo si la app se abre sin cobertura. */
export function rememberTrip(orgId: string, trip: Trip | null) {
  try {
    if (trip) localStorage.setItem(key(orgId), JSON.stringify(trip))
    else localStorage.removeItem(key(orgId))
  } catch {
    // sin almacenamiento: solo se pierde el viaje sin conexión
  }
}

/** Último viaje cargado con cobertura, o `null`. */
export function lastKnownTrip(orgId: string): Trip | null {
  try {
    const stored = localStorage.getItem(key(orgId))
    return stored ? (JSON.parse(stored) as Trip) : null
  } catch {
    return null
  }
}
