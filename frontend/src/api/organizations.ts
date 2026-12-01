import { request } from './client'

export type OrgKind = 'carrier' | 'shipper' | 'both'
export type VerificationStatus = 'pending' | 'verified' | 'rejected' | 'expired'

export interface Organization {
  id: string
  kind: OrgKind
  legalName: string
  taxId: string
  countryCode: string
  transportLicence: string | null
  verification: VerificationStatus
  createdAt: string
}

export interface CreateOrganization {
  kind: OrgKind
  legalName: string
  taxId: string
  transportLicence?: string
}

export interface CurrentUser {
  id: string
  email: string
  fullName: string
  /** Teléfono que verá la otra parte de una reserva en el chat. */
  phone: string | null
  locale: string
  operator: boolean
}

export const orgKindLabel: Record<OrgKind, string> = {
  carrier: 'Transportista',
  shipper: 'Cargador',
  both: 'Transportista y cargador',
}

export const listOrganizations = () => request<Organization[]>('/api/organizations')

export const createOrganization = (data: CreateOrganization) =>
  request<Organization>('/api/organizations', { method: 'POST', body: JSON.stringify(data) })

export const getCurrentUser = () => request<CurrentUser>('/api/me')

export const updateMyPhone = (phone: string) =>
  request<CurrentUser>('/api/me/phone', { method: 'PUT', body: JSON.stringify({ phone }) })
