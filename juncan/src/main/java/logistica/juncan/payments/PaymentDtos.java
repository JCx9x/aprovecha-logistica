package logistica.juncan.payments;

import java.time.OffsetDateTime;

public final class PaymentDtos {

    private PaymentDtos() {
    }

    /**
     * Cuenta de cobros (Stripe Connect Express) de la empresa transportista.
     * {@code status}: {@code disabled} (pagos sin configurar en este entorno), {@code not_connected},
     * {@code pending} (alta empezada o en revisión en Stripe) o {@code active} (ya puede cobrar).
     */
    public record PayoutAccountResponse(
            boolean paymentsEnabled,
            String status,
            boolean detailsSubmitted,
            boolean transfersActive,
            boolean payoutsEnabled) {
    }

    /** Enlace de un solo uso a una página de Stripe (onboarding, panel o pago). */
    public record RedirectResponse(String url) {
    }

    /**
     * Pago de una reserva. {@code status} es {@code null} si el cargador aún no ha empezado a
     * pagar. {@code carrierAmountCents} = {@code amountCents} - {@code feeCents} (comisión a cargo
     * del transportista). {@code canPay}: la empresa que consulta es el cargador y puede pagar ya.
     * {@code refundedCents}: lo reembolsado al cargador. {@code blockedByIncident}: hay una
     * incidencia abierta y la transferencia al transportista está retenida (E11-4).
     * {@code releaseAfter}: entregada la mercancía, cuándo se transferirá al transportista (el
     * retraso lo fija el operador en los ajustes, 24 h por defecto).
     */
    public record PaymentResponse(
            boolean paymentsEnabled,
            PaymentStatus status,
            int amountCents,
            int feeCents,
            int carrierAmountCents,
            boolean canPay,
            OffsetDateTime heldAt,
            OffsetDateTime releasedAt,
            OffsetDateTime releaseAfter,
            int refundedCents,
            OffsetDateTime refundedAt,
            boolean blockedByIncident,
            String failureReason) {
    }
}
