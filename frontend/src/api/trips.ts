import { request } from './client'

/** Posición WGS84 tal como viaja en la API. */
export interface GeoPoint {
  lat: number
  lon: number
}

export type TripStatus = 'draft' | 'published' | 'in_progress' | 'completed' | 'cancelled'
export type StopKind = 'origin' | 'own_stop' | 'pickup' | 'dropoff' | 'destination'
export type LoadSource = 'own' | 'booking'

export interface TripSummary {
  id: string
  status: TripStatus
  vehicleId: string
  driverId: string | null
  departureAt: string
  originAddress: string | null
  destinationAddress: string | null
  stopCount: number
  routeLengthM: number | null
}

export interface TripStop {
  id: string
  seq: number
  kind: StopKind
  location: GeoPoint
  address: string
  windowStart: string | null
  windowEnd: string | null
  arrivedAt: string | null
  departedAt: string | null
}

export interface TripLoad {
  id: string
  source: LoadSource
  bookingId: string | null
  pickupStopId: string
  dropoffStopId: string
  palletPositions: number
  weightKg: number
  volumeM3: number
}

/** Capacidad libre de un tramo (verde en la interfaz). */
export interface TripLeg {
  idx: number
  fromStopId: string
  toStopId: string
  freePositions: number
  freeWeightKg: number
  freeVolumeM3: number
}

export interface Trip {
  id: string
  orgId: string
  vehicleId: string
  driverId: string | null
  status: TripStatus
  departureAt: string
  departureFlexMin: number
  maxDetourKm: number
  maxDetourMin: number
  priceFloorCents: number | null
  routeLengthM: number | null
  createdAt: string
  stops: TripStop[]
  loads: TripLoad[]
  legs: TripLeg[]
}

export interface CreateTrip {
  vehicleId: string
  departureAt: string
  departureFlexMin?: number
  maxDetourKm?: number
  maxDetourMin?: number
  priceFloorCents?: number
  /** Conductor (miembro de la empresa); se le avisa al asignarlo. */
  driverId?: string
  stops: { location: GeoPoint; address: string; windowStart?: string; windowEnd?: string }[]
  ownLoads?: {
    pickupStopIndex: number
    dropoffStopIndex: number
    palletPositions: number
    weightKg: number
    volumeM3: number
  }[]
}

export const tripStatusLabel: Record<TripStatus, string> = {
  draft: 'Borrador',
  published: 'Publicado',
  in_progress: 'En ruta',
  completed: 'Completado',
  cancelled: 'Cancelado',
}

const base = (orgId: string) => `/api/organizations/${orgId}/trips`

export const listTrips = (orgId: string, status?: TripStatus) =>
  request<TripSummary[]>(base(orgId) + (status ? `?status=${status}` : ''))

export const getTrip = (orgId: string, tripId: string) => request<Trip>(`${base(orgId)}/${tripId}`)

export const createTrip = (orgId: string, data: CreateTrip) =>
  request<Trip>(base(orgId), { method: 'POST', body: JSON.stringify(data) })

export type TripTransition = 'publish' | 'start' | 'complete' | 'cancel'

export const changeTripStatus = (orgId: string, tripId: string, action: TripTransition) =>
  request<Trip>(`${base(orgId)}/${tripId}/${action}`, { method: 'POST' })

/** Asigna el conductor del viaje o lo quita con `null`; al conductor nuevo le llega un aviso. */
export const assignTripDriver = (orgId: string, tripId: string, driverId: string | null) =>
  request<Trip>(`${base(orgId)}/${tripId}/driver`, {
    method: 'PUT',
    body: JSON.stringify({ driverId }),
  })
