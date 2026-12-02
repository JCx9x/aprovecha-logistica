/**
 * API falsa para los tests de pantallas (web y app del conductor): responde a `fetch` con datos
 * con la misma forma que los DTO del backend. Un transportista y cargador con un viaje en ruta
 * Albacete → Córdoba → Sevilla → Cádiz y una coincidencia.
 */
import { vi } from 'vitest'
import type { Booking, BookingTracking } from '../api/bookings'
import type { Conversation } from '../api/chat'
import type { AppNotification } from '../api/notifications'
import type { LegalStatus, PublishLegalDocument, PublishedLegalDocument } from '../api/legal'
import type { Match, PriceEstimate } from '../api/matches'
import type { Offer } from '../api/offers'
import type { Member, Organization } from '../api/organizations'
import type { BookingPayment, PayoutAccount } from '../api/payments'
import type { PlatformSetting, PlatformSettings, SettingKey } from '../api/settings'
import type { Shipment, ShipmentSummary } from '../api/shipments'
import type { Trip, TripSummary } from '../api/trips'
import type { Vehicle } from '../api/vehicles'

const ORG = 'org-1'

export const organization: Organization = {
  id: ORG,
  kind: 'both',
  legalName: 'Transportes Ejemplo S.L.',
  taxId: 'B12345678',
  countryCode: 'ES',
  transportLicence: null,
  verification: 'verified',
  createdAt: '2026-11-01T08:00:00Z',
}

export const vehicle: Vehicle = {
  id: 'veh-1',
  orgId: ORG,
  plate: '4820-LBC',
  type: 'curtainsider',
  innerLengthMm: 13600,
  innerWidthMm: 2450,
  innerHeightMm: 2700,
  payloadKg: 24000,
  palletPositions: 33,
  volumeM3: 89.96,
  active: true,
}

const stop = (
  id: string,
  seq: number,
  kind: Trip['stops'][number]['kind'],
  address: string,
  lat: number,
  lon: number,
) => ({
  id,
  seq,
  kind,
  location: { lat, lon },
  address,
  windowStart: null,
  windowEnd: null,
  arrivedAt: null,
  departedAt: null,
})

export const trip: Trip = {
  id: 'trip-1',
  orgId: ORG,
  vehicleId: vehicle.id,
  driverId: null,
  status: 'in_progress',
  departureAt: '2026-12-10T06:00:00Z',
  departureFlexMin: 60,
  maxDetourKm: 40,
  maxDetourMin: 45,
  priceFloorCents: null,
  routeLengthM: 477000,
  createdAt: '2026-12-01T08:00:00Z',
  stops: [
    stop('s0', 1, 'origin', 'Albacete', 38.9943, -1.8585),
    stop('s1', 2, 'own_stop', 'Córdoba', 37.8882, -4.7794),
    stop('s2', 3, 'own_stop', 'Sevilla', 37.3891, -5.9845),
    stop('s3', 4, 'destination', 'Cádiz', 36.5271, -6.2886),
  ],
  loads: [
    {
      id: 'l1',
      source: 'own',
      bookingId: null,
      pickupStopId: 's0',
      dropoffStopId: 's3',
      palletPositions: 21,
      weightKg: 12000,
      volumeM3: 57.25,
    },
    {
      id: 'l2',
      source: 'own',
      bookingId: null,
      pickupStopId: 's1',
      dropoffStopId: 's2',
      palletPositions: 4,
      weightKg: 2400,
      volumeM3: 10.9,
    },
  ],
  legs: [
    {
      idx: 0,
      fromStopId: 's0',
      toStopId: 's1',
      freePositions: 12,
      freeWeightKg: 12000,
      freeVolumeM3: 32.71,
    },
    {
      idx: 1,
      fromStopId: 's1',
      toStopId: 's2',
      freePositions: 8,
      freeWeightKg: 9600,
      freeVolumeM3: 21.81,
    },
    {
      idx: 2,
      fromStopId: 's2',
      toStopId: 's3',
      freePositions: 12,
      freeWeightKg: 12000,
      freeVolumeM3: 32.71,
    },
  ],
}

export const tripSummary: TripSummary = {
  id: trip.id,
  status: trip.status,
  vehicleId: vehicle.id,
  driverId: null,
  departureAt: trip.departureAt,
  originAddress: 'Albacete',
  destinationAddress: 'Cádiz',
  stopCount: 4,
  routeLengthM: trip.routeLengthM,
}

export const shipment: Shipment = {
  id: 'shp-1',
  orgId: ORG,
  createdBy: 'user-1',
  status: 'matched',
  category: 'general_palletised',
  pickup: {
    location: { lat: 38.7622, lon: -3.3844 },
    address: 'Valdepeñas',
    from: '2026-12-10T07:30:00Z',
    to: '2026-12-10T10:00:00Z',
  },
  dropoff: {
    location: { lat: 37.8882, lon: -4.7794 },
    address: 'Córdoba',
    from: '2026-12-10T12:00:00Z',
    to: '2026-12-10T18:00:00Z',
  },
  totalPositions: 4,
  totalWeightKg: 2400,
  totalVolumeM3: 6.14,
  targetPriceCents: 28000,
  notes: 'Muelle 3',
  createdAt: '2026-12-01T09:00:00Z',
  items: [],
  warnings: [],
}

export const shipmentSummary: ShipmentSummary = {
  id: shipment.id,
  status: shipment.status,
  pickupAddress: shipment.pickup.address,
  pickupFrom: shipment.pickup.from,
  dropoffAddress: shipment.dropoff.address,
  dropoffTo: shipment.dropoff.to,
  totalPositions: 4,
  totalWeightKg: 2400,
  totalVolumeM3: 6.14,
  targetPriceCents: 28000,
}

export const match: Match = {
  id: 'match-1',
  origin: 'auto',
  status: 'suggested',
  fromLegIdx: 0,
  toLegIdx: 0,
  detourM: 14000,
  score: 82.5,
  createdAt: '2026-12-01T09:01:00Z',
  trip: {
    id: trip.id,
    orgId: 'org-2',
    status: trip.status,
    departureAt: trip.departureAt,
    originAddress: 'Albacete',
    destinationAddress: 'Cádiz',
  },
  shipment: {
    id: shipment.id,
    orgId: ORG,
    pickupAddress: 'Valdepeñas',
    pickupFrom: shipment.pickup.from,
    pickupTo: shipment.pickup.to,
    dropoffAddress: 'Córdoba',
    dropoffFrom: shipment.dropoff.from,
    dropoffTo: shipment.dropoff.to,
    totalPositions: 4,
    totalWeightKg: 2400,
    totalVolumeM3: 6.14,
    targetPriceCents: 28000,
  },
}

/** Oferta pendiente del transportista (otra empresa) sobre la coincidencia. */
export const offer: Offer = {
  id: 'offer-1',
  matchId: match.id,
  madeByOrgId: 'org-2',
  madeByUserId: 'user-2',
  madeByMe: false,
  amountCents: 30000,
  conditions: 'Descarga con transpaleta',
  status: 'pending',
  expiresAt: '2026-12-03T09:00:00Z',
  createdAt: '2026-12-01T09:00:00Z',
}

/** Precio recomendado de la coincidencia (E8-1). */
export const priceEstimate: PriceEstimate = {
  id: 'est-1',
  matchId: match.id,
  formulaVersion: 'coste-v1',
  recommendedCents: 27000,
  extraKm: 12.5,
  extraMin: 11,
  carriedKm: 248.8,
  spaceShare: 0.1212,
  weightShare: 0.1,
  tollsCents: null,
  handlingCents: 3000,
  floorCents: 5000,
  floorApplied: false,
  estimated: true,
  lines: [
    {
      concept: 'Espacio',
      detail: '12 % del tráiler (4 de 33 posiciones) durante 248,8 km',
      cents: 5397,
    },
    { concept: 'Desvío', detail: '12,5 km extra (unos 11 min)', cents: 2238 },
    { concept: 'Peajes', detail: 'Sin datos hasta tener rutas de camión', cents: 0 },
    { concept: 'Carga y descarga', detail: 'Recogida y entrega', cents: 3000 },
    { concept: 'Margen del transportista', detail: '10 %', cents: 1064 },
  ],
  createdAt: '2026-12-01T09:00:00Z',
}

/** Reserva de la coincidencia, con la recogida ya hecha (el conductor salió de Valdepeñas). */
export const booking: Booking = {
  id: 'booking-1',
  matchId: match.id,
  offerId: offer.id,
  status: 'picked_up',
  myRole: 'shipper',
  priceCents: 30000,
  platformFeeCents: 0,
  termsVersion: 'borrador-2026-11',
  confirmedAt: '2026-12-01T09:52:00Z',
  carrier: { orgId: 'org-2', legalName: 'Camiones Ejemplo S.L.' },
  shipper: { orgId: ORG, legalName: organization.legalName },
  trip: {
    id: trip.id,
    status: 'in_progress',
    departureAt: trip.departureAt,
    vehiclePlate: vehicle.plate,
    driverName: 'Manuel R.',
  },
  shipment: {
    id: shipment.id,
    totalPositions: 4,
    totalWeightKg: 2400,
    totalVolumeM3: 6.14,
    notes: 'Muelle 3',
  },
  pickup: {
    ...stop('s-p', 1.5, 'pickup', 'Valdepeñas', 38.7622, -3.3844),
    stopId: 's-p',
    windowStart: shipment.pickup.from,
    windowEnd: shipment.pickup.to,
    arrivedAt: '2026-12-10T08:30:00Z',
    departedAt: '2026-12-10T08:55:00Z',
  },
  dropoff: {
    ...stop('s-d', 1.75, 'dropoff', 'Córdoba', 37.8882, -4.7794),
    stopId: 's-d',
    windowStart: shipment.dropoff.from,
    windowEnd: shipment.dropoff.to,
  },
  events: [
    {
      fromStatus: null,
      toStatus: 'confirmed',
      note: 'Oferta aceptada',
      createdAt: '2026-12-01T09:52:00Z',
    },
    {
      fromStatus: 'confirmed',
      toStatus: 'picked_up',
      note: 'Recogida registrada por el conductor',
      createdAt: '2026-12-10T08:50:00Z',
    },
  ],
  proofs: [
    {
      id: 'proof-1',
      stage: 'pickup',
      receiverName: null,
      remarks: 'Un palé con el film roto',
      photoCount: 1,
      hasSignature: false,
      location: { lat: 38.7622, lon: -3.3844 },
      recordedAt: '2026-12-10T08:50:00Z',
      createdAt: '2026-12-10T08:50:00Z',
    },
  ],
  // Ya recogida: no se puede cancelar
  cancellation: {
    canCancel: false,
    feeCents: 0,
    freeUntil: '2026-12-09T08:00:00Z',
    cancelledAt: null,
    cancelledBy: null,
    reason: null,
  },
  incidents: [],
}

/** Seguimiento activo de la reserva con la última posición del camión. */
export const tracking: BookingTracking = {
  state: 'active',
  startedAt: '2026-12-10T08:50:00Z',
  endedAt: null,
  lastPosition: {
    location: { lat: 38.3, lon: -3.9 },
    recordedAt: '2026-12-10T09:40:00Z',
    speedKmh: 82.5,
    accuracyM: 8,
  },
}

/** Pago de la reserva: el cargador ya pagó y Stripe lo retiene hasta la entrega (E9-2). */
export const payment: BookingPayment = {
  paymentsEnabled: true,
  status: 'held',
  amountCents: 30000,
  feeCents: 1500,
  carrierAmountCents: 28500,
  canPay: false,
  heldAt: '2026-12-01T10:05:00Z',
  releasedAt: null,
  releaseAfter: null,
  refundedCents: 0,
  refundedAt: null,
  blockedByIncident: false,
  failureReason: null,
}

/** Cuenta de cobros de la empresa (transportista y cargador): sin activar todavía (E9-1). */
export const payoutAccount: PayoutAccount = {
  paymentsEnabled: true,
  status: 'not_connected',
  detailsSubmitted: false,
  transfersActive: false,
  payoutsEnabled: false,
}

/** Chat de la coincidencia (E10-1): un mensaje del cargador y la reserva ya hecha. */
export const conversation: Conversation = {
  matchId: 'match-1',
  bookingId: 'booking-1',
  counterpart: { orgId: 'org-2', legalName: 'Distribuciones Sur S.A.' },
  contacts: [{ fullName: 'Lucía Martín', role: 'owner', phone: '+34 600 111 222' }],
  unread: 0,
  messages: [
    {
      id: 1,
      matchId: 'match-1',
      senderOrgId: 'org-2',
      senderName: 'Lucía Martín',
      body: '¿Podéis cargar a las 8?',
      createdAt: '2026-12-01T09:00:00Z',
      readAt: '2026-12-01T09:01:00Z',
    },
  ],
}

/** Avisos del usuario (E10-2): una oferta sin leer. */
export const notifications: AppNotification[] = [
  {
    id: 7,
    kind: 'offer_received',
    orgId: ORG,
    title: 'Nueva oferta: 300 €',
    body: 'Distribuciones Sur S.A. te propone 300 € por la carga Valdepeñas → Córdoba.',
    link: '/coincidencias/match-1?viaje=trip-1',
    readAt: null,
    createdAt: '2026-12-01T09:05:00Z',
  },
]

const setting = (
  key: SettingKey,
  value: number,
  min: number,
  max: number,
  decimal = false,
): PlatformSetting => ({ key, value, defaultValue: value, min, max, decimal, updatedAt: null })

/** Ajustes de la plataforma (backoffice): todos con su valor por defecto. */
export const platformSettings: PlatformSettings = {
  settings: [
    setting('bookingFeePercent', 5, 0, 50, true),
    setting('cancellationFreeHours', 24, 0, 720),
    setting('cancellationLateFeePercent', 20, 0, 100, true),
    setting('payoutDelayHours', 24, 0, 720),
    setting('pricingCostPerKmCents', 179, 1, 10000),
    setting('pricingMarginPercent', 10, 0, 100, true),
    setting('pricingMinimumCents', 5000, 0, 1000000),
    setting('trackingRetentionDays', 30, 1, 365),
  ],
}

/** Condiciones legales vigentes, ya aceptadas (los tests de aceptación las sustituyen). */
export const legalStatus: LegalStatus = {
  pending: false,
  documents: [
    {
      id: 'legal-terms-1',
      kind: 'terms',
      version: 'borrador-2026-11',
      title: 'Condiciones generales de uso',
      body: 'TEXTO PROVISIONAL.\n\n1. Objeto. JunCan pone en contacto a transportistas y cargadores.',
      publishedAt: '2026-11-01T00:00:00Z',
      acceptedAt: '2026-11-20T09:00:00Z',
    },
    {
      id: 'legal-privacy-1',
      kind: 'privacy',
      version: 'borrador-2026-11',
      title: 'Política de privacidad',
      body: 'TEXTO PROVISIONAL.\n\n1. Responsable.',
      publishedAt: '2026-11-01T00:00:00Z',
      acceptedAt: '2026-11-20T09:00:00Z',
    },
  ],
}

/** El mismo estado con las dos versiones sin aceptar. */
export const pendingLegalStatus: LegalStatus = {
  pending: true,
  documents: legalStatus.documents.map((d) => ({ ...d, acceptedAt: null })),
}

export const legalDocuments: PublishedLegalDocument[] = legalStatus.documents.map((d) => ({
  id: d.id,
  kind: d.kind,
  version: d.version,
  title: d.title,
  body: d.body,
  publishedAt: d.publishedAt,
  current: true,
  acceptances: 3,
}))

/** Personas de la empresa: la propietaria y un conductor invitado. */
export const members: Member[] = [
  { userId: 'user-1', fullName: 'Marta Ruiz', email: 'marta@example.com', role: 'owner' },
  { userId: 'user-2', fullName: 'Manuel Rodríguez', email: 'manuel@example.com', role: 'driver' },
]

const api = `/api/organizations/${ORG}`
const routes: Record<string, unknown> = {
  '/actuator/health': { status: 'UP' },
  '/api/organizations': [organization],
  [`${api}/vehicles`]: [vehicle],
  [`${api}/members`]: members,
  [`${api}/trips`]: [tripSummary],
  [`${api}/trips/${trip.id}`]: trip,
  [`${api}/trips/${trip.id}/matches`]: [match],
  [`${api}/shipments`]: [shipmentSummary],
  [`${api}/shipments/${shipment.id}`]: shipment,
  [`${api}/shipments/${shipment.id}/matches`]: [match],
  [`${api}/matches/${match.id}/offers`]: [offer],
  [`${api}/matches/${match.id}/price-estimate`]: priceEstimate,
  [`${api}/bookings`]: [booking],
  [`${api}/bookings/${booking.id}`]: booking,
  [`${api}/bookings/${booking.id}/tracking`]: tracking,
  [`${api}/tracking/sessions`]: [],
  [`${api}/bookings/${booking.id}/payment`]: payment,
  [`${api}/payout-account`]: payoutAccount,
  [`${api}/matches/match-1/conversation`]: conversation,
  [`${api}/matches/match-1/messages`]: [],
  '/api/me/notifications': notifications,
  '/api/me/notifications/unread-count': { count: 1 },
  '/api/me/notification-settings': { emailEnabled: true, pushEnabled: true },
  '/api/operator/settings': platformSettings,
  '/api/legal/status': legalStatus,
  '/api/operator/legal/documents': legalDocuments,
}

const json = (status: number, body: unknown) => ({
  ok: status < 400,
  status,
  json: async () => body,
  blob: async () => new Blob(['x'], { type: 'image/jpeg' }),
})

/**
 * Sustituye `fetch` por la API falsa. Las altas (POST) devuelven el viaje, la mercancía o la
 * oferta; las acciones sobre una oferta la devuelven con el estado nuevo; los enlaces a Stripe,
 * una URL de Stripe. `overrides` cambia la respuesta de algunas rutas GET en un test.
 */
export function installFakeApi(overrides: Record<string, unknown> = {}) {
  const responses = { ...routes, ...overrides }
  const fetchMock = vi.fn<(url: string, init?: RequestInit) => Promise<ReturnType<typeof json>>>(
    async (url, init) => {
      const path = url.split('?')[0]!
      if (init?.method === 'PUT' && path === '/api/operator/settings') {
        const { values } = JSON.parse(init.body as string) as {
          values: Record<string, number | null>
        }
        return json(200, {
          settings: platformSettings.settings.map((s) =>
            s.key in values
              ? {
                  ...s,
                  value: values[s.key] ?? s.defaultValue,
                  updatedAt: values[s.key] == null ? null : '2026-12-01T12:00:00Z',
                }
              : s,
          ),
        })
      }
      if (init?.method === 'PUT' && path.endsWith('/driver')) {
        const { driverId } = JSON.parse(init.body as string) as { driverId: string | null }
        return json(200, { ...trip, driverId })
      }
      if (init?.method === 'POST') {
        if (path === '/api/legal/acceptances') return json(200, legalStatus)
        if (path === '/api/operator/legal/documents') {
          const body = JSON.parse(String(init.body)) as PublishLegalDocument
          return json(201, {
            ...body,
            id: 'legal-new',
            publishedAt: '2026-12-02T09:00:00Z',
            current: true,
            acceptances: 0,
          })
        }
        if (path.endsWith('/matches/search')) return json(200, [match])
        if (path.endsWith('/payment/checkout') || path.includes('/payout-account/')) {
          return json(200, { url: 'https://checkout.stripe.com/c/pay/cs_test_1' })
        }
        if (path === '/api/operator/matches') return json(201, { ...match, origin: 'manual' })
        if (path.endsWith('/cancel')) {
          return json(200, {
            ...booking,
            status: 'cancelled',
            cancellation: {
              ...booking.cancellation,
              canCancel: false,
              cancelledAt: '2026-12-02T10:00:00Z',
              cancelledBy: booking.myRole,
            },
          })
        }
        if (path.endsWith('/incidents')) {
          return json(201, {
            id: 'inc-1',
            kind: 'damage',
            description: 'Palé roto',
            openedBy: booking.myRole,
            blocksPayout: true,
            createdAt: '2026-12-10T19:00:00Z',
            resolvedAt: null,
            outcome: null,
            resolution: null,
          })
        }
        if (path.endsWith('/messages')) {
          const body = JSON.parse(String(init.body)) as { body: string }
          return json(201, {
            ...conversation.messages[0]!,
            id: 2,
            senderOrgId: ORG,
            senderName: 'Yo',
            body: body.body,
          })
        }
        if (
          path.endsWith('/read') ||
          path.endsWith('/read-all') ||
          path.includes('/push-devices')
        ) {
          return json(204, undefined)
        }
        if (path.endsWith('/offers')) return json(201, { ...offer, id: 'offer-2', madeByMe: true })
        if (path.includes('/offers/')) {
          const status = { accept: 'accepted', reject: 'rejected', withdraw: 'withdrawn' }
          const verb = path.split('/').pop() as keyof typeof status
          return json(200, { ...offer, status: status[verb] })
        }
        if (path.includes('/trips')) return json(201, trip)
        if (path.includes('/shipments')) return json(201, shipment)
      }
      return path in responses
        ? json(200, responses[path])
        : json(404, { title: 'Not Found', detail: 'No existe' })
    },
  )
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}
