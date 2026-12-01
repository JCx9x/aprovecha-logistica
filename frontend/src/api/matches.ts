import { request } from './client'
import type { TripStatus } from './trips'

export type MatchStatus =
  'suggested' | 'contacted' | 'negotiating' | 'accepted' | 'rejected' | 'expired'

/** Datos operativos del viaje que ve el cargador (sin contacto hasta la reserva). */
export interface MatchTripInfo {
  id: string
  orgId: string
  status: TripStatus
  departureAt: string
  originAddress: string | null
  destinationAddress: string | null
}

/** Datos operativos de la mercancía que ve el transportista. */
export interface MatchShipmentInfo {
  id: string
  orgId: string
  pickupAddress: string
  pickupFrom: string
  pickupTo: string
  dropoffAddress: string
  dropoffFrom: string
  dropoffTo: string
  totalPositions: number
  totalWeightKg: number
  totalVolumeM3: number
  targetPriceCents: number | null
}

export interface Match {
  id: string
  origin: 'auto' | 'manual'
  status: MatchStatus
  fromLegIdx: number
  toLegIdx: number
  /** Estimación del desvío en metros (ida y vuelta en línea recta desde la ruta). */
  detourM: number | null
  /** 100 = sin desvío, 0 = desvío máximo que admite el transportista. */
  score: number
  createdAt: string
  trip: MatchTripInfo
  shipment: MatchShipmentInfo
}

export const matchStatusLabel: Record<MatchStatus, string> = {
  suggested: 'Sugerida',
  contacted: 'Contactada',
  negotiating: 'En negociación',
  accepted: 'Aceptada',
  rejected: 'Rechazada',
  expired: 'Caducada',
}

const org = (orgId: string) => `/api/organizations/${orgId}`

/** Busca viajes compatibles con la mercancía y devuelve todas sus coincidencias. */
export const searchMatches = (orgId: string, shipmentId: string, radiusKm?: number) =>
  request<Match[]>(
    `${org(orgId)}/shipments/${shipmentId}/matches/search` +
      (radiusKm ? `?radiusKm=${radiusKm}` : ''),
    { method: 'POST' },
  )

export const listShipmentMatches = (orgId: string, shipmentId: string) =>
  request<Match[]>(`${org(orgId)}/shipments/${shipmentId}/matches`)

export const listTripMatches = (orgId: string, tripId: string) =>
  request<Match[]>(`${org(orgId)}/trips/${tripId}/matches`)

/** Línea de la explicación del precio recomendado (importe en céntimos). */
export interface PriceLine {
  concept: string
  detail: string
  cents: number
}

/**
 * Precio recomendado de aprovechamiento (E8-1) con su explicación. `estimated`: km en línea
 * recta por un factor de carretera (sin rutas reales); `tollsCents` es `null` sin datos de peajes.
 */
export interface PriceEstimate {
  id: string
  matchId: string
  formulaVersion: string
  recommendedCents: number
  extraKm: number
  extraMin: number
  carriedKm: number
  spaceShare: number
  weightShare: number
  tollsCents: number | null
  handlingCents: number
  floorCents: number
  floorApplied: boolean
  estimated: boolean
  lines: PriceLine[]
  createdAt: string
}

export const getPriceEstimate = (orgId: string, matchId: string) =>
  request<PriceEstimate>(`${org(orgId)}/matches/${matchId}/price-estimate`)
