/**
 * Lectura de un viaje de la API para las pantallas: tramos con nombres y distancia, tramo en
 * curso, siguiente parada y planta del tráiler. Lo usan la web y la app del conductor.
 *
 * Se comparte con la app del conductor (mobile/): solo imports relativos.
 */
import type { Trip, TripStop, TripSummary } from '../api/trips'
import type { TrailerSlot } from '../components/TrailerGrid.vue'
import { distanceM } from './places'

export type LegState = 'done' | 'in_transit' | 'next' | 'scheduled'

export const legStateLabel: Record<LegState, string> = {
  done: 'Completado',
  in_transit: 'En tránsito',
  next: 'Siguiente',
  scheduled: 'Programado',
}

export interface LegView {
  idx: number
  from: TripStop
  to: TripStop
  /** Distancia en línea recta entre las paradas (la ruta real llegará con el proveedor de mapas). */
  distanceM: number
  freePositions: number
  freeWeightKg: number
  freeVolumeM3: number
  /** Metros lineales libres: 3 europalés por cada 1,20 m de caja. */
  freeLinearM: number
  state: LegState
}

/** Índice del tramo en curso: el primero cuyo destino aún no se ha alcanzado. */
export function currentLegIdx(trip: Trip): number {
  const stops = trip.stops
  for (let i = 1; i < stops.length; i++) {
    if (!stops[i]!.arrivedAt) return i - 1
  }
  return Math.max(0, stops.length - 2)
}

export function legViews(trip: Trip): LegView[] {
  const byId = new Map(trip.stops.map((s) => [s.id, s]))
  const current = currentLegIdx(trip)
  return [...trip.legs]
    .sort((a, b) => a.idx - b.idx)
    .flatMap((leg) => {
      const from = byId.get(leg.fromStopId)
      const to = byId.get(leg.toStopId)
      if (!from || !to) return []
      let state: LegState = 'scheduled'
      if (trip.status === 'completed') state = 'done'
      else if (trip.status === 'in_progress') {
        state =
          leg.idx < current
            ? 'done'
            : leg.idx === current
              ? 'in_transit'
              : leg.idx === current + 1
                ? 'next'
                : 'scheduled'
      } else if (trip.status === 'published' && leg.idx === 0) state = 'next'
      return [
        {
          idx: leg.idx,
          from,
          to,
          distanceM: distanceM(from.location, to.location),
          freePositions: leg.freePositions,
          freeWeightKg: leg.freeWeightKg,
          freeVolumeM3: Number(leg.freeVolumeM3),
          freeLinearM: Math.round((leg.freePositions / 3) * 1.2 * 10) / 10,
          state,
        },
      ]
    })
}

/** Siguiente parada por alcanzar (después del origen), o `undefined` si ya terminó. */
export function nextStop(trip: Trip): TripStop | undefined {
  return trip.stops.slice(1).find((s) => !s.arrivedAt)
}

/**
 * Viaje que se muestra como «activo»: el que está en ruta o, si no hay, el publicado que sale
 * antes (y si tampoco, el borrador más próximo).
 */
export function pickActiveTrip(trips: TripSummary[]): TripSummary | undefined {
  const by = (status: TripSummary['status']) =>
    trips
      .filter((t) => t.status === status)
      .sort((a, b) => a.departureAt.localeCompare(b.departureAt))[0]
  return by('in_progress') ?? by('published') ?? by('draft')
}

/**
 * Planta del tráiler en un tramo: las cargas que viajan en ese tramo ocupan posiciones desde la
 * cabina (etiqueta «Propia» o «Reserva»); el resto hasta la capacidad libre del tramo, en verde.
 */
export function trailerSlots(trip: Trip, legIdx: number, totalPositions: number): TrailerSlot[] {
  const order = new Map(trip.stops.map((s, i) => [s.id, i]))
  const leg = trip.legs.find((l) => l.idx === legIdx)
  const occupied = Math.max(0, totalPositions - (leg?.freePositions ?? totalPositions))
  const labels: string[] = []
  for (const load of trip.loads) {
    const from = order.get(load.pickupStopId) ?? 0
    const to = order.get(load.dropoffStopId) ?? 0
    if (from <= legIdx && legIdx < to) {
      const label = load.source === 'own' ? 'Propia' : 'Reserva'
      for (let i = 0; i < load.palletPositions; i++) labels.push(label)
    }
  }
  return Array.from({ length: totalPositions }, (_, i) => ({
    n: i + 1,
    load: i < occupied ? (labels[i] ?? 'Ocupado') : null,
  }))
}

/** Fecha y hora en español peninsular: «mar 10 dic, 07:00». */
export function formatDateTime(iso: string | null | undefined): string {
  if (!iso) return 'Sin hora'
  return new Date(iso).toLocaleString('es-ES', {
    weekday: 'short',
    day: 'numeric',
    month: 'short',
    hour: '2-digit',
    minute: '2-digit',
  })
}

/** Hora «07:00». */
export function formatTime(iso: string | null | undefined): string {
  if (!iso) return '--:--'
  return new Date(iso).toLocaleTimeString('es-ES', { hour: '2-digit', minute: '2-digit' })
}
