import { request } from './client'

export interface Vehicle {
  id: string
  orgId: string
  plate: string
  type: 'curtainsider'
  innerLengthMm: number
  innerWidthMm: number
  innerHeightMm: number
  payloadKg: number
  palletPositions: number
  volumeM3: number
  active: boolean
}

export interface CreateVehicle {
  plate: string
  payloadKg: number
  volumeM3: number
  palletPositions?: number
}

export const listVehicles = (orgId: string) =>
  request<Vehicle[]>(`/api/organizations/${orgId}/vehicles`)

export const createVehicle = (orgId: string, data: CreateVehicle) =>
  request<Vehicle>(`/api/organizations/${orgId}/vehicles`, {
    method: 'POST',
    body: JSON.stringify(data),
  })
