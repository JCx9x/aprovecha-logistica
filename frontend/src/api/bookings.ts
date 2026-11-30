import { request } from './client'
import type { GeoPoint, StopKind, TripStatus } from './trips'

export type BookingStatus =
  | 'confirmed'
  | 'paid'
  | 'picked_up'
  | 'in_transit'
  | 'delivered'
  | 'closed'
  | 'incident'
  | 'cancelled'

export interface BookingParty {
  orgId: string
  legalName: string
}

/** Parada de recogida o entrega que la reserva insertó en el viaje. */
export interface BookingStop {
  stopId: string
  kind: StopKind
  location: GeoPoint
  address: string
  windowStart: string | null
  windowEnd: string | null
  arrivedAt: string | null
  departedAt: string | null
}

export interface BookingEvent {
  fromStatus: BookingStatus | null
  toStatus: BookingStatus
  note: string | null
  createdAt: string
}

/** Reserva (E9): nace al aceptar una oferta. Importes en céntimos. */
export interface Booking {
  id: string
  matchId: string
  offerId: string
  status: BookingStatus
  /** Papel de la empresa activa en la reserva. */
  myRole: 'carrier' | 'shipper'
  priceCents: number
  platformFeeCents: number
  termsVersion: string
  confirmedAt: string
  carrier: BookingParty
  shipper: BookingParty
  trip: {
    id: string
    status: TripStatus
    departureAt: string
    vehiclePlate: string
    driverName: string | null
  }
  shipment: {
    id: string
    totalPositions: number
    totalWeightKg: number
    totalVolumeM3: number
    notes: string | null
  }
  pickup: BookingStop | null
  dropoff: BookingStop | null
  events: BookingEvent[]
}

export const bookingStatusLabel: Record<BookingStatus, string> = {
  confirmed: 'Confirmada',
  paid: 'Pagada',
  picked_up: 'Recogida',
  in_transit: 'En tránsito',
  delivered: 'Entregada',
  closed: 'Cerrada',
  incident: 'Con incidencia',
  cancelled: 'Cancelada',
}

const bookings = (orgId: string) => `/api/organizations/${orgId}/bookings`

/** Reservas de la empresa; con `matchId`, la de esa coincidencia (como mucho una). */
export const listBookings = (orgId: string, filter: { matchId?: string } = {}) =>
  request<Booking[]>(bookings(orgId) + (filter.matchId ? `?matchId=${filter.matchId}` : ''))

export const getBooking = (orgId: string, bookingId: string) =>
  request<Booking>(`${bookings(orgId)}/${bookingId}`)
