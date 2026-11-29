import { request } from './client'

export type VerificationDocumentType = 'tax_id' | 'transport_licence' | 'goods_insurance'
export type VerificationStatus = 'pending' | 'verified' | 'rejected' | 'expired'

export interface VerificationDocument {
  id: string
  orgId: string
  docType: VerificationDocumentType
  originalFilename: string
  contentType: string
  sizeBytes: number
  expiresOn: string | null
  status: VerificationStatus
  rejectionReason: string | null
  reviewedAt: string | null
  createdAt: string
}

export interface OperatorVerificationDocument extends VerificationDocument {
  legalName: string
  taxId: string
}

const base = (orgId: string) => `/api/organizations/${orgId}/verification-documents`

export const listVerificationDocuments = (orgId: string) =>
  request<VerificationDocument[]>(base(orgId))

export const uploadVerificationDocument = (
  orgId: string,
  docType: VerificationDocumentType,
  file: File,
  expiresOn: string,
) => {
  const body = new FormData()
  body.append('docType', docType)
  if (expiresOn) body.append('expiresOn', expiresOn)
  body.append('file', file)
  return request<VerificationDocument>(base(orgId), { method: 'POST', body })
}

const operatorBase = '/api/operator/verification-documents'

export const listPendingVerificationDocuments = () =>
  request<OperatorVerificationDocument[]>(operatorBase)

export const approveVerificationDocument = (id: string) =>
  request<VerificationDocument>(`${operatorBase}/${id}/approve`, { method: 'POST' })

export const rejectVerificationDocument = (id: string, reason: string) =>
  request<VerificationDocument>(`${operatorBase}/${id}/reject`, {
    method: 'POST',
    body: JSON.stringify({ reason }),
  })

export const verificationDocumentLabel: Record<VerificationDocumentType, string> = {
  tax_id: 'CIF/NIF',
  transport_licence: 'Tarjeta de transporte',
  goods_insurance: 'Seguro de mercancías',
}

export const verificationStatusLabel: Record<VerificationStatus, string> = {
  pending: 'Pendiente de revisión',
  verified: 'Verificado',
  rejected: 'Rechazado',
  expired: 'Caducado',
}
