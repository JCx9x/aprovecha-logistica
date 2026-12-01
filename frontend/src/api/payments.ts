import { request } from './client'

/**
 * Cuenta de cobros del transportista en Stripe Connect (E9-1). `disabled`: los pagos no están
 * configurados en este entorno; `pending`: alta empezada o en revisión; `active`: ya cobra.
 */
export interface PayoutAccount {
  paymentsEnabled: boolean
  status: 'disabled' | 'not_connected' | 'pending' | 'active'
  detailsSubmitted: boolean
  transfersActive: boolean
  payoutsEnabled: boolean
}

export type PaymentStatus = 'pending' | 'held' | 'released' | 'refunded' | 'failed'

/**
 * Pago de una reserva (E9-2). Importes en céntimos; `carrierAmountCents` es el precio menos la
 * comisión de la plataforma (a cargo del transportista). `status` es `null` si aún no se ha pagado.
 * `refundedCents`: lo reembolsado al cargador (cancelación o incidencia). `blockedByIncident`: la
 * transferencia está retenida por una incidencia abierta. `releaseAfter`: entregada la mercancía,
 * desde cuándo se transferirá al transportista (el retraso lo fija el operador).
 */
export interface BookingPayment {
  paymentsEnabled: boolean
  status: PaymentStatus | null
  amountCents: number
  feeCents: number
  carrierAmountCents: number
  canPay: boolean
  heldAt: string | null
  releasedAt: string | null
  releaseAfter: string | null
  refundedCents: number
  refundedAt: string | null
  blockedByIncident: boolean
  failureReason: string | null
}

interface Redirect {
  url: string
}

const org = (orgId: string) => `/api/organizations/${orgId}`

export const getPayoutAccount = (orgId: string) =>
  request<PayoutAccount>(`${org(orgId)}/payout-account`)

/** Enlace al alta de Stripe (crea la cuenta Express la primera vez). */
export const createOnboardingLink = (orgId: string) =>
  request<Redirect>(`${org(orgId)}/payout-account/onboarding-link`, { method: 'POST' })

/** Enlace al panel Express del transportista. */
export const createDashboardLink = (orgId: string) =>
  request<Redirect>(`${org(orgId)}/payout-account/dashboard-link`, { method: 'POST' })

export const getBookingPayment = (orgId: string, bookingId: string) =>
  request<BookingPayment>(`${org(orgId)}/bookings/${bookingId}/payment`)

/** Sesión de Stripe Checkout para que el cargador pague la reserva. */
export const startCheckout = (orgId: string, bookingId: string) =>
  request<Redirect>(`${org(orgId)}/bookings/${bookingId}/payment/checkout`, { method: 'POST' })

/** Lleva el navegador a una página de Stripe. Aparte para poder sustituirlo en los tests. */
export const redirectTo = (url: string) => window.location.assign(url)
