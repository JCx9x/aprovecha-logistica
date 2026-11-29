/**
 * Coincidencia de la API vista como «oportunidad» en las tarjetas y en el mapa, desde el lado
 * del transportista (mercancía que cabe en su viaje) o del cargador (viaje que lleva su carga).
 */
import type { Match } from '@/api/matches'
import { formatDateTime } from './trip'

export interface Opportunity {
  matchId: string
  tripId: string
  shipmentId: string
  /** Enlace a la ficha de la coincidencia con el contexto desde el que se ve. */
  link: string
  legLabel: string
  origin: string
  destination: string
  window: string
  pickupFrom: string
  /** Recogida en menos de 24 h. */
  urgent: boolean
  pallets: number
  weightKg: number
  volumeM3: number
  detourM: number
  /** Precio orientativo del cargador; `null` si lo deja a negociar. */
  priceCents: number | null
  pricePerPalletCents: number | null
  score: number
  status: Match['status']
}

const DAY_MS = 24 * 60 * 60 * 1000

export function toOpportunity(
  m: Match,
  side: 'carrier' | 'shipper',
  legNames?: (idx: number) => string,
): Opportunity {
  const s = m.shipment
  const legs =
    m.fromLegIdx === m.toLegIdx
      ? `tramo ${m.fromLegIdx + 1}`
      : `tramos ${m.fromLegIdx + 1}-${m.toLegIdx + 1}`
  const named = legNames ? `${legNames(m.fromLegIdx)} (${legs})` : legs
  return {
    matchId: m.id,
    tripId: m.trip.id,
    shipmentId: s.id,
    link:
      side === 'carrier'
        ? `/coincidencias/${m.id}?viaje=${m.trip.id}`
        : `/coincidencias/${m.id}?envio=${s.id}`,
    legLabel:
      side === 'carrier'
        ? named
        : `${m.trip.originAddress ?? '?'} → ${m.trip.destinationAddress ?? '?'}`,
    origin: s.pickupAddress,
    destination: s.dropoffAddress,
    window: `Recogida ${formatDateTime(s.pickupFrom)} - ${formatDateTime(s.pickupTo)}`,
    pickupFrom: s.pickupFrom,
    urgent: new Date(s.pickupFrom).getTime() - Date.now() < DAY_MS,
    pallets: s.totalPositions,
    weightKg: s.totalWeightKg,
    volumeM3: Number(s.totalVolumeM3),
    detourM: m.detourM ?? 0,
    priceCents: s.targetPriceCents,
    pricePerPalletCents:
      s.targetPriceCents != null && s.totalPositions > 0
        ? Math.round(s.targetPriceCents / s.totalPositions)
        : null,
    score: Number(m.score),
    status: m.status,
  }
}
