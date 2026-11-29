import { request } from './client'

export type OfferStatus =
  'pending' | 'countered' | 'accepted' | 'rejected' | 'expired' | 'withdrawn'

/** Ronda de negociación de una coincidencia (E8-2). Importes en céntimos. */
export interface Offer {
  id: string
  matchId: string
  madeByOrgId: string
  madeByUserId: string
  /** La oferta es de la empresa activa (la de la ruta). */
  madeByMe: boolean
  amountCents: number
  conditions: string | null
  status: OfferStatus
  expiresAt: string
  createdAt: string
}

export interface CreateOfferRequest {
  amountCents: number
  conditions?: string
  /** De 1 a 168; 48 por defecto. */
  expiresInHours?: number
}

export const offerStatusLabel: Record<OfferStatus, string> = {
  pending: 'Pendiente',
  countered: 'Contraofertada',
  accepted: 'Aceptada',
  rejected: 'Rechazada',
  expired: 'Caducada',
  withdrawn: 'Retirada',
}

const offers = (orgId: string, matchId: string) =>
  `/api/organizations/${orgId}/matches/${matchId}/offers`

/** Historial de ofertas, de la más antigua a la más reciente. */
export const listOffers = (orgId: string, matchId: string) =>
  request<Offer[]>(offers(orgId, matchId))

/** Oferta o contraoferta (si la pendiente es de la otra parte, pasa a `countered`). */
export const makeOffer = (orgId: string, matchId: string, body: CreateOfferRequest) =>
  request<Offer>(offers(orgId, matchId), { method: 'POST', body: JSON.stringify(body) })

const action =
  (verb: 'accept' | 'reject' | 'withdraw') => (orgId: string, matchId: string, offerId: string) =>
    request<Offer>(`${offers(orgId, matchId)}/${offerId}/${verb}`, { method: 'POST' })

/** La otra parte acepta: la coincidencia queda `accepted`. */
export const acceptOffer = action('accept')
/** La otra parte la rechaza. */
export const rejectOffer = action('reject')
/** Quien la hizo la retira. */
export const withdrawOffer = action('withdraw')
