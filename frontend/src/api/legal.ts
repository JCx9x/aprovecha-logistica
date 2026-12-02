/**
 * Condiciones legales versionadas y su aceptación expresa (ver docs/api.md, «Condiciones
 * legales»). Se comparte con la app del conductor (mobile/): solo imports relativos.
 */
import { request } from './client'

export type LegalDocumentKind = 'terms' | 'privacy'

/** Versión vigente de un documento; `acceptedAt` es `null` si la persona no la ha aceptado. */
export interface CurrentLegalDocument {
  id: string
  kind: LegalDocumentKind
  version: string
  title: string
  /** Texto plano: los párrafos van separados por una línea en blanco. */
  body: string
  publishedAt: string
  acceptedAt: string | null
}

export interface LegalStatus {
  /** Hay alguna versión vigente sin aceptar: el resto de la API responde 428. */
  pending: boolean
  documents: CurrentLegalDocument[]
}

/** Una versión publicada, para el operador. */
export interface PublishedLegalDocument {
  id: string
  kind: LegalDocumentKind
  version: string
  title: string
  body: string
  publishedAt: string
  current: boolean
  acceptances: number
}

export interface PublishLegalDocument {
  kind: LegalDocumentKind
  version: string
  title: string
  body: string
}

export const legalKindLabels: Record<LegalDocumentKind, string> = {
  terms: 'Condiciones generales de uso',
  privacy: 'Política de privacidad',
}

export const getLegalStatus = () => request<LegalStatus>('/api/legal/status')

export const acceptLegalDocuments = (documentIds: string[]) =>
  request<LegalStatus>('/api/legal/acceptances', {
    method: 'POST',
    body: JSON.stringify({ documentIds }),
  })

export const listLegalDocuments = () =>
  request<PublishedLegalDocument[]>('/api/operator/legal/documents')

export const publishLegalDocument = (document: PublishLegalDocument) =>
  request<PublishedLegalDocument>('/api/operator/legal/documents', {
    method: 'POST',
    body: JSON.stringify(document),
  })
