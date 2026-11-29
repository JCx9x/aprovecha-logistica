import type { Trip, TripStop } from '@web/api/trips'

/** Qué hace el conductor en una parada: palés que recoge y que entrega. */
export function stopActivity(trip: Trip, stop: TripStop): string {
  const pickup = trip.loads
    .filter((l) => l.pickupStopId === stop.id)
    .reduce((sum, l) => sum + l.palletPositions, 0)
  const dropoff = trip.loads
    .filter((l) => l.dropoffStopId === stop.id)
    .reduce((sum, l) => sum + l.palletPositions, 0)
  const parts = [
    pickup ? `Recogida ${pickup} palés` : '',
    dropoff ? `Entrega ${dropoff} palés` : '',
  ].filter(Boolean)
  if (parts.length) return parts.join(' · ')
  return stop.kind === 'destination' ? 'Destino final' : 'Parada de paso'
}
