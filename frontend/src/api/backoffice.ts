import { request } from './client'
import type { Match } from './matches'
import type { ShipmentStatus } from './shipments'
import type { GeoPoint, TripStatus } from './trips'

/** Viaje abierto de cualquier empresa (backoffice, E5-1). */
export interface OperatorTrip {
  id: string
  orgId: string
  orgName: string
  status: TripStatus
  departureAt: string
  originAddress: string | null
  destinationAddress: string | null
  stops: { address: string; location: GeoPoint }[]
  /** Posiciones libres de cada tramo, en orden. */
  freePositions: number[]
  minFreePositions: number
  maxDetourKm: number
  priceFloorCents: number | null
}

/** Mercancía publicada sin reservar de cualquier empresa (backoffice, E5-1). */
export interface OperatorShipment {
  id: string
  orgId: string
  orgName: string
  status: ShipmentStatus
  pickupAddress: string
  pickupLocation: GeoPoint
  pickupFrom: string
  pickupTo: string
  dropoffAddress: string
  dropoffLocation: GeoPoint
  dropoffFrom: string
  dropoffTo: string
  totalPositions: number
  totalWeightKg: number
  totalVolumeM3: number
  targetPriceCents: number | null
  createdAt: string
}

/** Métricas del piloto (E12-1). `closeRate` de 0 a 1; importes en céntimos. */
export interface PilotMetrics {
  from: string
  to: string
  corridor: string | null
  tripsPublished: number
  shipmentsPublished: number
  matches: number
  manualMatches: number
  bookings: number
  cancelledBookings: number
  deliveredBookings: number
  closeRate: number | null
  avgPriceCents: number | null
  avgPricePerPalletCents: number | null
  avgHoursToMatch: number | null
  openIncidents: number
}

/** Corredor (texto en las direcciones) y fechas `AAAA-MM-DD`. */
export interface BackofficeFilter {
  corridor?: string
  from?: string
  to?: string
}

function query(filter: BackofficeFilter) {
  const params = new URLSearchParams()
  for (const [key, value] of Object.entries(filter)) if (value) params.set(key, value)
  const text = params.toString()
  return text ? `?${text}` : ''
}

export const listOperatorTrips = (filter: BackofficeFilter = {}) =>
  request<OperatorTrip[]>(`/api/operator/trips${query(filter)}`)

export const listOperatorShipments = (filter: BackofficeFilter = {}) =>
  request<OperatorShipment[]>(`/api/operator/shipments${query(filter)}`)

/** Coincidencia manual: se propone a las dos partes como una más (E5-2). */
export const createManualMatch = (tripId: string, shipmentId: string) =>
  request<Match>('/api/operator/matches', {
    method: 'POST',
    body: JSON.stringify({ tripId, shipmentId }),
  })

export const getPilotMetrics = (filter: BackofficeFilter = {}) =>
  request<PilotMetrics>(`/api/operator/metrics${query(filter)}`)
