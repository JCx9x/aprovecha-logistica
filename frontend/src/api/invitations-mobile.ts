import { request } from './client'
export const acceptDriverInvitation = (token: string) => request<{ orgId: string; legalName: string; role: string }>('/api/invitations/' + encodeURIComponent(token) + '/accept', { method: 'POST' })
