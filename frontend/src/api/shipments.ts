import { request } from './client'
import type { GeoPoint } from './trips'

export type ShipmentStatus =
  'draft' | 'open' | 'matched' | 'booked' | 'delivered' | 'expired' | 'cancelled'
export type PalletType = 'euro' | 'american' | 'other'

export interface ShipmentSummary {
  id: string
  status: ShipmentStatus
  pickupAddress: string
  pickupFrom: string
  dropoffAddress: string
  dropoffTo: string
  totalPositions: number
  totalWeightKg: number
  totalVolumeM3: number
  targetPriceCents: number | null
}

/** Lugar y ventana horaria [from, to). */
export interface Place {
  location: GeoPoint
  address: string
  from: string
  to: string
}

export interface ShipmentItem {
  id: string
  pallet: PalletType
  quantity: number
  lengthMm: number
  widthMm: number
  heightMm: number
  weightKg: number
  stackable: boolean
  fragile: boolean
}

export interface Shipment {
  id: string
  orgId: string
  createdBy: string
  status: ShipmentStatus
  category: 'general_palletised'
  pickup: Place
  dropoff: Place
  totalPositions: number
  totalWeightKg: number
  totalVolumeM3: number
  targetPriceCents: number | null
  notes: string | null
  createdAt: string
  items: ShipmentItem[]
  warnings: string[]
}

export interface CreateShipment {
  pickup: Place
  dropoff: Place
  items: {
    pallet?: PalletType
    quantity: number
    lengthMm?: number
    widthMm?: number
    heightMm: number
    weightKg: number
    stackable?: boolean
    fragile?: boolean
  }[]
  targetPriceCents?: number
  notes?: string
}

export const shipmentStatusLabel: Record<ShipmentStatus, string> = {
  draft: 'Borrador',
  open: 'Publicada',
  matched: 'Con coincidencias',
  booked: 'Reservada',
  delivered: 'Entregada',
  expired: 'Caducada',
  cancelled: 'Cancelada',
}

const base = (orgId: string) => `/api/organizations/${orgId}/shipments`

export const listShipments = (orgId: string, status?: ShipmentStatus) =>
  request<ShipmentSummary[]>(base(orgId) + (status ? `?status=${status}` : ''))

export const getShipment = (orgId: string, shipmentId: string) =>
  request<Shipment>(`${base(orgId)}/${shipmentId}`)

export const createShipment = (orgId: string, data: CreateShipment) =>
  request<Shipment>(base(orgId), { method: 'POST', body: JSON.stringify(data) })

export const publishShipment = (orgId: string, shipmentId: string) =>
  request<Shipment>(`${base(orgId)}/${shipmentId}/publish`, { method: 'POST' })

export const cancelShipment = (orgId: string, shipmentId: string) =>
  request<Shipment>(`${base(orgId)}/${shipmentId}/cancel`, { method: 'POST' })
