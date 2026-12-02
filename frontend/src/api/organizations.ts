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

export type MemberRole = 'owner' | 'dispatcher' | 'driver' | 'shipper_user'

/** Persona de la empresa (`GET …/members`). */
export interface Member {
  userId: string
  fullName: string
  email: string
  role: MemberRole
}

export const memberRoleLabel: Record<MemberRole, string> = {
  owner: 'Propietario',
  dispatcher: 'Gestor',
  driver: 'Conductor',
  shipper_user: 'Cargador',
}

/**
 * Quién puede conducir un viaje: primero los conductores y después el resto de la empresa
 * (el propietario de una empresa pequeña también conduce). Los usuarios cargadores no.
 */
export const driverCandidates = (members: Member[]) =>
  members
    .filter((m) => m.role !== 'shipper_user')
    .sort(
      (a, b) =>
        Number(b.role === 'driver') - Number(a.role === 'driver') ||
        a.fullName.localeCompare(b.fullName, 'es'),
    )

export const orgKindLabel: Record<OrgKind, string> = {
  carrier: 'Transportista',
  shipper: 'Cargador',
  both: 'Transportista y cargador',
}

export const listOrganizations = () => request<Organization[]>('/api/organizations')

export const createOrganization = (data: CreateOrganization) =>
  request<Organization>('/api/organizations', { method: 'POST', body: JSON.stringify(data) })

export const listMembers = (orgId: string) =>
  request<Member[]>(`/api/organizations/${orgId}/members`)

export const getCurrentUser = () => request<CurrentUser>('/api/me')

export const updateMyPhone = (phone: string) =>
  request<CurrentUser>('/api/me/phone', { method: 'PUT', body: JSON.stringify({ phone }) })
