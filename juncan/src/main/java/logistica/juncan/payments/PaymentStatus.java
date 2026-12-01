package logistica.juncan.payments;

import com.fasterxml.jackson.annotation.JsonValue;
import jakarta.persistence.EnumeratedValue;

/**
 * Estado de un pago (enum {@code payment_status}): {@code pending} (esperando al cargador en
 * Stripe Checkout) → {@code held} (cobrado; Stripe lo retiene en el saldo de la plataforma) →
 * {@code released} (transferido al transportista tras la entrega). Salidas: {@code failed} (el
 * pago no se completó; se puede reintentar) y {@code refunded} (reembolsado al cargador, del todo
 * o salvo la penalización por cancelación tardía: ver {@code refunded_cents}).
 */
public enum PaymentStatus {
    PENDING("pending"),
    HELD("held"),
    RELEASED("released"),
    REFUNDED("refunded"),
    FAILED("failed");

    @EnumeratedValue
    @JsonValue
    private final String value;

    PaymentStatus(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }

    /** El cargador todavía puede pagar (no hay cobro hecho ni reembolsado). */
    public boolean isPayable() {
        return this == PENDING || this == FAILED;
    }
}
