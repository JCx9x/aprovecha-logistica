import { request, requestBlob } from './client'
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
  proofs: BookingProof[]
  cancellation: BookingCancellation
  incidents: Incident[]
}

/**
 * Cancelación (E9-4). Sin cancelar: si la empresa activa puede cancelar ya (`canCancel`), la
 * penalización que pagaría (`feeCents`) y hasta cuándo es gratis para el cargador (`freeUntil`).
 * Cancelada: quién, cuándo, el motivo y la penalización aplicada.
 */
export interface BookingCancellation {
  canCancel: boolean
  feeCents: number
  freeUntil: string | null
  cancelledAt: string | null
  cancelledBy: 'carrier' | 'shipper' | null
  reason: string | null
}

export type IncidentKind = 'delay' | 'damage' | 'missing' | 'no_show' | 'other'
export type IncidentOutcome = 'release' | 'refund'

/** Incidencia (E11-4): mientras está abierta, la transferencia al transportista queda retenida. */
export interface Incident {
  id: string
  kind: IncidentKind
  description: string
  openedBy: 'carrier' | 'shipper'
  blocksPayout: boolean
  createdAt: string
  resolvedAt: string | null
  outcome: IncidentOutcome | null
  resolution: string | null
}

export const incidentKindLabel: Record<IncidentKind, string> = {
  delay: 'Retraso',
  damage: 'Daños en la mercancía',
  missing: 'Falta mercancía',
  no_show: 'No se presentó',
  other: 'Otra',
}

export const incidentOutcomeLabel: Record<IncidentOutcome, string> = {
  release: 'Se paga al transportista',
  refund: 'Se reembolsa al cargador',
}

/** Prueba de recogida o entrega (E11-3). Fotos y firma se descargan con `getProofFile`. */
export interface BookingProof {
  id: string
  stage: 'pickup' | 'dropoff'
  receiverName: string | null
  remarks: string | null
  photoCount: number
  hasSignature: boolean
  location: GeoPoint | null
  /** Cuándo la registró el conductor; si fue sin conexión, antes de `createdAt` (llegada al servidor). */
  recordedAt: string
  createdAt: string
}

/** Seguimiento GPS de la reserva; la posición solo llega mientras está activo (E11-2). */
export interface BookingTracking {
  state: 'none' | 'active' | 'ended'
  startedAt: string | null
  endedAt: string | null
  lastPosition: {
    location: GeoPoint
    recordedAt: string
    speedKmh: number | null
    accuracyM: number | null
  } | null
}

/** Sesión de seguimiento activa del conductor. */
export interface TrackingSession {
  id: string
  bookingId: string
  tripId: string
  startedAt: string
}

/** Posición tal y como la guarda `location_pings`: hora UTC, km/h y metros. */
export interface TrackingPing {
  recordedAt: string
  location: GeoPoint
  speedKmh: number | null
  accuracyM: number | null
}

/** Datos de una prueba. Recogida: al menos una foto. Entrega: firma y nombre de quien recibe. */
export interface ProofInput {
  photos: Blob[]
  signature?: Blob | null
  receiverName?: string
  remarks?: string
  location?: GeoPoint | null
  /** Solo en la recogida: el conductor acepta compartir su ubicación hasta la entrega. */
  trackingConsent?: boolean
  /** Identificador de la prueba en el móvil: si se reenvía, el servidor no la registra dos veces. */
  clientRequestId?: string
  /** Cuándo se registró en el móvil (ISO 8601), si se envía más tarde por falta de cobertura. */
  recordedAt?: string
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

function proofForm(input: ProofInput): FormData {
  const body = new FormData()
  input.photos.forEach((photo, i) =>
    body.append('photos', photo, `foto-${i + 1}.${extension(photo)}`),
  )
  if (input.signature)
    body.append('signature', input.signature, `firma.${extension(input.signature)}`)
  if (input.receiverName) body.append('receiverName', input.receiverName)
  if (input.remarks) body.append('remarks', input.remarks)
  if (input.location) {
    body.append('lat', String(input.location.lat))
    body.append('lon', String(input.location.lon))
  }
  if (input.trackingConsent) body.append('trackingConsent', 'true')
  if (input.clientRequestId) body.append('clientRequestId', input.clientRequestId)
  if (input.recordedAt) body.append('recordedAt', input.recordedAt)
  return body
}

const extension = (blob: Blob) => (blob.type.split('/')[1] ?? 'bin').replace('jpeg', 'jpg')

/** Registra la recogida con su prueba (E11-3). */
export const recordPickup = (orgId: string, bookingId: string, input: ProofInput) =>
  request<Booking>(`${bookings(orgId)}/${bookingId}/pickup`, {
    method: 'POST',
    body: proofForm(input),
  })

/** Registra la entrega con firma; cierra el seguimiento. */
export const recordDropoff = (orgId: string, bookingId: string, input: ProofInput) =>
  request<Booking>(`${bookings(orgId)}/${bookingId}/dropoff`, {
    method: 'POST',
    body: proofForm({ ...input, trackingConsent: false }),
  })

/** Foto (`index` desde 0) o firma (`'signature'`) de una prueba. */
export const getProofFile = (
  orgId: string,
  bookingId: string,
  proofId: string,
  file: number | 'signature',
) =>
  requestBlob(
    `${bookings(orgId)}/${bookingId}/proofs/${proofId}/` +
      (file === 'signature' ? 'signature' : `photos/${file}`),
  )

/** Cancela la reserva antes de la recogida (E9-4); el reembolso sigue la política de cancelación. */
export const cancelBooking = (orgId: string, bookingId: string, reason?: string) =>
  request<Booking>(`${bookings(orgId)}/${bookingId}/cancel`, {
    method: 'POST',
    body: JSON.stringify({ reason: reason?.trim() || null }),
  })

/** Abre una incidencia que retiene el pago al transportista hasta que el operador la resuelva. */
export const openIncident = (
  orgId: string,
  bookingId: string,
  input: { kind: IncidentKind; description: string },
) =>
  request<Incident>(`${bookings(orgId)}/${bookingId}/incidents`, {
    method: 'POST',
    body: JSON.stringify(input),
  })

/** Incidencia vista por el operador, con los datos de la reserva. */
export interface OperatorIncident {
  incident: Incident
  bookingId: string
  bookingStatus: BookingStatus
  priceCents: number
  carrier: BookingParty
  shipper: BookingParty
  route: string
}

/** Incidencias para el operador: abiertas (por defecto) o las últimas. */
export const listOperatorIncidents = (open = true) =>
  request<OperatorIncident[]>(`/api/operator/incidents?open=${open}`)

export const resolveIncident = (id: string, outcome: IncidentOutcome, resolution: string) =>
  request<OperatorIncident>(`/api/operator/incidents/${id}/resolve`, {
    method: 'POST',
    body: JSON.stringify({ outcome, resolution }),
  })

export const getTracking = (orgId: string, bookingId: string) =>
  request<BookingTracking>(`${bookings(orgId)}/${bookingId}/tracking`)

export const startBookingTracking = (orgId: string, bookingId: string) =>
  request<BookingTracking>(`${bookings(orgId)}/${bookingId}/tracking`, {
    method: 'POST',
    body: JSON.stringify({ consent: true }),
  })

export const stopBookingTracking = (orgId: string, bookingId: string) =>
  request<BookingTracking>(`${bookings(orgId)}/${bookingId}/tracking/stop`, { method: 'POST' })

/** Sesiones de seguimiento activas del usuario: la app manda posiciones mientras haya alguna. */
export const listMyTrackingSessions = (orgId: string) =>
  request<TrackingSession[]>(`/api/organizations/${orgId}/tracking/sessions`)

export const sendTrackingPings = (orgId: string, pings: TrackingPing[]) =>
  request<{ sessions: number; accepted: number }>(`/api/organizations/${orgId}/tracking/pings`, {
    method: 'POST',
    body: JSON.stringify({ pings }),
  })
