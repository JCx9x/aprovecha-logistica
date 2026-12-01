import { request } from './client'

export type InvitationStatus = 'PENDING' | 'ACCEPTED' | 'REVOKED' | 'EXPIRED'
export interface DriverInvitation {
  id: string
  orgId: string
  invitedEmail: string | null
  expiresAt: string
  status: InvitationStatus
  token?: string | null
  inviteUrl?: string | null
}

export const listDriverInvitations = (orgId: string) =>
  request<DriverInvitation[]>(`/api/organizations/${orgId}/driver-invitations`)
export const createDriverInvitation = (orgId: string, data: { email?: string; expiresInHours: number }) =>
  request<DriverInvitation>(`/api/organizations/${orgId}/driver-invitations`, {
    method: 'POST',
    body: JSON.stringify(data),
  })
export const revokeDriverInvitation = (orgId: string, id: string) =>
  request<void>(`/api/organizations/${orgId}/driver-invitations/${id}/revoke`, { method: 'POST' })
