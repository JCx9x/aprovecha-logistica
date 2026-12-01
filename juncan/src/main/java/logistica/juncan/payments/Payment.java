package logistica.juncan.payments;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Pago de una reserva ({@code payments}, uno por reserva en el MVP). Modelo de Stripe
 * <em>separate charges and transfers</em>: el cargador paga el precio pactado a la plataforma
 * ({@code amount_cents}) y, tras la entrega, se transfiere al transportista el precio menos la
 * comisión ({@code fee_cents}).
 */
@Entity
@Table(name = "payments")
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "booking_id", nullable = false, unique = true)
    private UUID bookingId;

    @Column(name = "stripe_payment_intent", unique = true)
    private String stripePaymentIntent;

    @Column(name = "stripe_transfer_id", unique = true)
    private String stripeTransferId;

    @Column(name = "stripe_checkout_session", unique = true)
    private String stripeCheckoutSession;

    @Column(name = "checkout_url")
    private String checkoutUrl;

    @Column(name = "checkout_expires_at")
    private OffsetDateTime checkoutExpiresAt;

    @Column(name = "amount_cents", nullable = false)
    private int amountCents;

    @Column(name = "fee_cents", nullable = false)
    private int feeCents;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "payment_status")
    private PaymentStatus status = PaymentStatus.PENDING;

    @Column(name = "stripe_refund_id", unique = true)
    private String stripeRefundId;

    /** Lo reembolsado al cargador (todo, o el precio menos la penalización por cancelación tardía). */
    @Column(name = "refunded_cents", nullable = false)
    private int refundedCents;

    @Column(name = "refunded_at")
    private OffsetDateTime refundedAt;

    @Column(name = "failure_reason")
    private String failureReason;

    @Column(name = "held_at")
    private OffsetDateTime heldAt;

    @Column(name = "released_at")
    private OffsetDateTime releasedAt;

    @Column(name = "release_after")
    private OffsetDateTime releaseAfter;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt = now();

    protected Payment() {
    }

    Payment(UUID bookingId, int amountCents, int feeCents) {
        this.bookingId = bookingId;
        this.amountCents = amountCents;
        this.feeCents = feeCents;
    }

    private static OffsetDateTime now() {
        return OffsetDateTime.now(ZoneOffset.UTC);
    }

    /** Importe que recibe el transportista: el precio menos la comisión de la plataforma. */
    public int carrierAmountCents() {
        return amountCents - feeCents;
    }

    /** Hay una sesión de Checkout abierta que todavía se puede usar durante un rato. */
    boolean hasOpenCheckout() {
        return checkoutUrl != null && checkoutExpiresAt != null && checkoutExpiresAt.isAfter(now().plusMinutes(2));
    }

    void startCheckout(String sessionId, String url, OffsetDateTime expiresAt) {
        this.stripeCheckoutSession = sessionId;
        this.checkoutUrl = url;
        this.checkoutExpiresAt = expiresAt;
        this.status = PaymentStatus.PENDING;
        this.failureReason = null;
        touch();
    }

    /** La sesión de Checkout ha caducado sin pagar: la próxima vez se crea otra. */
    void clearCheckout() {
        this.checkoutUrl = null;
        this.checkoutExpiresAt = null;
        touch();
    }

    void markHeld(String paymentIntentId) {
        this.status = PaymentStatus.HELD;
        this.stripePaymentIntent = paymentIntentId;
        this.heldAt = now();
        this.failureReason = null;
        this.checkoutUrl = null;
        this.checkoutExpiresAt = null;
        touch();
    }

    void markFailed(String reason) {
        this.status = PaymentStatus.FAILED;
        this.failureReason = reason;
        this.checkoutUrl = null;
        this.checkoutExpiresAt = null;
        touch();
    }

    /** Tras la entrega: la transferencia al transportista se hará a partir de {@code at}. */
    void scheduleRelease(OffsetDateTime at) {
        this.releaseAfter = at;
        touch();
    }

    /** Se intenta la transferencia programada (salga bien o no): el reintento es del operador. */
    void clearReleaseSchedule() {
        this.releaseAfter = null;
        touch();
    }

    /** La transferencia al transportista falló: el pago sigue retenido y se puede reintentar. */
    void recordReleaseError(String reason) {
        this.failureReason = reason;
        touch();
    }

    void markReleased(String transferId) {
        this.status = PaymentStatus.RELEASED;
        this.stripeTransferId = transferId;
        this.releasedAt = now();
        this.failureReason = null;
        touch();
    }

    /** Reembolso hecho por la plataforma (cancelación o incidencia, E9-4 y E11-4). */
    void markRefunded(String refundId, int cents) {
        this.status = PaymentStatus.REFUNDED;
        this.stripeRefundId = refundId;
        this.refundedCents = cents;
        this.refundedAt = now();
        this.failureReason = null;
        touch();
    }

    /** Reembolso total hecho desde el panel de Stripe (webhook {@code charge.refunded}). */
    void markRefundedExternally() {
        if (status == PaymentStatus.REFUNDED) {
            return;
        }
        this.status = PaymentStatus.REFUNDED;
        this.refundedCents = amountCents;
        this.refundedAt = now();
        touch();
    }

    /**
     * Se transfirió al transportista la penalización de una cancelación tardía. Si no hubo nada
     * que reembolsar (penalización del 100 %), el pago queda {@code released}.
     */
    void markCompensated(String transferId) {
        this.stripeTransferId = transferId;
        this.releasedAt = now();
        this.failureReason = null;
        if (status == PaymentStatus.HELD) {
            this.status = PaymentStatus.RELEASED;
        }
        touch();
    }

    private void touch() {
        this.updatedAt = now();
    }

    public UUID getId() { return id; }
    public UUID getBookingId() { return bookingId; }
    public String getStripePaymentIntent() { return stripePaymentIntent; }
    public String getStripeTransferId() { return stripeTransferId; }
    public String getStripeCheckoutSession() { return stripeCheckoutSession; }
    public String getCheckoutUrl() { return checkoutUrl; }
    public OffsetDateTime getCheckoutExpiresAt() { return checkoutExpiresAt; }
    public int getAmountCents() { return amountCents; }
    public int getFeeCents() { return feeCents; }
    public PaymentStatus getStatus() { return status; }
    public String getStripeRefundId() { return stripeRefundId; }
    public int getRefundedCents() { return refundedCents; }
    public OffsetDateTime getRefundedAt() { return refundedAt; }
    public String getFailureReason() { return failureReason; }
    public OffsetDateTime getHeldAt() { return heldAt; }
    public OffsetDateTime getReleasedAt() { return releasedAt; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
    public OffsetDateTime getReleaseAfter() { return releaseAfter; }
}
