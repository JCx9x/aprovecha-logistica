package logistica.juncan.payments;

import java.util.Optional;
import java.util.UUID;
import logistica.juncan.bookings.Booking;
import logistica.juncan.bookings.BookingService;
import logistica.juncan.bookings.BookingStatus;
import logistica.juncan.payments.PaymentDtos.PaymentResponse;
import logistica.juncan.payments.StripeApi.CheckoutRequest;
import logistica.juncan.payments.StripeApi.CheckoutSession;
import logistica.juncan.payments.StripeApi.CheckoutSessionState;
import logistica.juncan.payments.StripeApi.TransferRequest;
import logistica.juncan.shared.BusinessRuleException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cobro de una reserva (E9-2) con Stripe y <em>separate charges and transfers</em>:
 * <ol>
 *   <li>El cargador paga el precio pactado en Stripe Checkout ({@link #checkout}).</li>
 *   <li>El webhook confirma el cobro: el pago pasa a {@code held} y la reserva a {@code paid}.
 *       Stripe retiene el dinero; la plataforma nunca lo custodia en una cuenta propia.</li>
 *   <li>Al llegar la reserva a {@code delivered} (prueba de entrega), se transfiere al
 *       transportista el precio menos la comisión ({@link #release}); la comisión se queda en
 *       el saldo de la plataforma.</li>
 * </ol>
 * Solo ven el pago las dos partes de la reserva; solo el cargador paga.
 */
@Service
@Transactional(readOnly = true)
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final StripeSettings settings;
    private final StripeApi stripe;
    private final PaymentRepository payments;
    private final BookingService bookings;
    private final PayoutAccountService payoutAccounts;

    public PaymentService(StripeSettings settings, StripeApi stripe, PaymentRepository payments,
            BookingService bookings, PayoutAccountService payoutAccounts) {
        this.settings = settings;
        this.stripe = stripe;
        this.payments = payments;
        this.bookings = bookings;
        this.payoutAccounts = payoutAccounts;
    }

    /**
     * Pago de la reserva para una de sus partes. Si hay un Checkout abierto, se pregunta a Stripe
     * por si ya se pagó y el webhook no ha llegado (p. ej. en local sin el Stripe CLI).
     */
    @Transactional
    public PaymentResponse get(UUID orgId, UUID bookingId) {
        Booking booking = bookings.getForParty(orgId, bookingId);
        Optional<Payment> payment = payments.findByBookingIdForUpdate(bookingId);
        if (settings.enabled() && payment.isPresent() && payment.get().getStatus() == PaymentStatus.PENDING
                && payment.get().getStripeCheckoutSession() != null) {
            try {
                CheckoutSessionState s = stripe.retrieveCheckoutSession(payment.get().getStripeCheckoutSession());
                applyCheckoutState(payment.get(), s.status(), s.paymentStatus(), s.paymentIntentId());
            } catch (PaymentProviderException e) {
                log.warn("Reserva {}: no se pudo consultar el pago en Stripe", bookingId, e);
            }
        }
        return toResponse(booking, payment.orElse(null), orgId);
    }

    /**
     * Abre (o reutiliza, si sigue vigente) la sesión de Stripe Checkout para que el cargador pague
     * la reserva y devuelve su URL.
     */
    @Transactional
    public String checkout(UUID orgId, UUID bookingId) {
        if (!settings.enabled()) {
            throw new BusinessRuleException("Los pagos no están configurados en este entorno");
        }
        Booking booking = bookings.getForParty(orgId, bookingId);
        if (!booking.getShipperOrgId().equals(orgId)) {
            throw new BusinessRuleException("Solo el cargador paga la reserva");
        }
        if (booking.getStatus() == BookingStatus.CANCELLED || booking.getStatus() == BookingStatus.CLOSED) {
            throw new BusinessRuleException("La reserva está %s".formatted(
                    booking.getStatus() == BookingStatus.CANCELLED ? "cancelada" : "cerrada"));
        }
        Payment payment = payments.findByBookingIdForUpdate(bookingId)
                .orElseGet(() -> payments.saveAndFlush(new Payment(bookingId, booking.getPriceCents(),
                        booking.getPlatformFeeCents())));
        if (!payment.getStatus().isPayable()) {
            throw new BusinessRuleException("La reserva ya está pagada");
        }
        if (payment.hasOpenCheckout()) {
            return payment.getCheckoutUrl();
        }
        // El dinero tiene que poder llegar al transportista antes de cobrarlo
        payoutAccounts.requireReadyToBeBooked(booking.getCarrierOrgId());
        String back = "/operaciones/" + bookingId;
        CheckoutSession session = stripe.createCheckoutSession(new CheckoutRequest(bookingId, payment.getId(),
                payment.getAmountCents(), settings.currency(), "Transporte de mercancía · reserva "
                        + bookingId.toString().substring(0, 8),
                settings.webUrl(back + "?pago=ok"), settings.webUrl(back + "?pago=cancelado")));
        payment.startCheckout(session.id(), session.url(), session.expiresAt());
        return session.url();
    }

    /**
     * Transfiere al transportista su parte de un pago retenido. Se llama al entregar
     * ({@link PaymentReleaseListener}) y, si Stripe falló, se puede reintentar. Sin pago retenido
     * (pagos desactivados o el cargador no pagó) no hace nada.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void release(UUID bookingId) {
        Optional<Payment> found = payments.findByBookingIdForUpdate(bookingId);
        if (found.isEmpty() || found.get().getStatus() != PaymentStatus.HELD) {
            log.info("Reserva {} entregada sin pago retenido: no hay nada que transferir", bookingId);
            return;
        }
        Payment payment = found.get();
        Booking booking = bookings.getInternal(bookingId);
        Optional<String> destination = payoutAccounts.destinationFor(booking.getCarrierOrgId());
        if (destination.isEmpty()) {
            payment.recordReleaseError("El transportista no tiene la cuenta de cobros activa");
            log.warn("Reserva {}: el transportista no tiene la cuenta de Stripe activa", bookingId);
            return;
        }
        try {
            String transfer = stripe.createTransfer(new TransferRequest(bookingId, payment.getId(),
                    payment.getStripePaymentIntent(), destination.get(), payment.carrierAmountCents(),
                    settings.currency()));
            payment.markReleased(transfer);
            log.info("Reserva {}: transferidos {} céntimos al transportista ({})", bookingId,
                    payment.carrierAmountCents(), transfer);
        } catch (PaymentProviderException e) {
            payment.recordReleaseError(e.getMessage());
            log.error("Reserva {}: falló la transferencia al transportista", bookingId, e);
        }
    }

    /** Reintento manual de la transferencia (operador). */
    @Transactional
    public PaymentResponse retryRelease(UUID bookingId) {
        Booking booking = bookings.getInternal(bookingId);
        if (booking.getStatus() != BookingStatus.DELIVERED && booking.getStatus() != BookingStatus.CLOSED) {
            throw new BusinessRuleException("La reserva todavía no está entregada");
        }
        release(bookingId);
        return toResponse(booking, payments.findByBookingId(bookingId).orElse(null), null);
    }

    // --- Webhooks (StripeWebhookService) ---

    /** {@code checkout.session.completed} y {@code checkout.session.async_payment_*}. */
    @Transactional
    void onCheckoutSession(String sessionId, String status, String paymentStatus, String paymentIntentId) {
        payments.findBySessionForUpdate(sessionId)
                .ifPresentOrElse(p -> applyCheckoutState(p, status, paymentStatus, paymentIntentId),
                        () -> log.warn("Sesión de Checkout {} sin pago en la plataforma", sessionId));
    }

    @Transactional
    void onCheckoutFailed(String sessionId) {
        payments.findBySessionForUpdate(sessionId).filter(p -> p.getStatus() == PaymentStatus.PENDING)
                .ifPresent(p -> p.markFailed("El pago no se ha completado; puedes intentarlo de nuevo"));
    }

    @Transactional
    void onCheckoutExpired(String sessionId) {
        payments.findBySessionForUpdate(sessionId).filter(p -> p.getStatus() == PaymentStatus.PENDING)
                .ifPresent(Payment::clearCheckout);
    }

    /** {@code charge.refunded}: un reembolso total hecho desde el panel de Stripe. */
    @Transactional
    void onRefunded(String paymentIntentId) {
        payments.findByPaymentIntentForUpdate(paymentIntentId).ifPresent(Payment::markRefunded);
    }

    private void applyCheckoutState(Payment payment, String status, String paymentStatus, String paymentIntentId) {
        if (!"complete".equals(status) || !"paid".equals(paymentStatus)) {
            return; // sin pagar, o pago asíncrono (p. ej. SEPA) aún en curso
        }
        if (!payment.getStatus().isPayable()) {
            if (paymentIntentId != null && !paymentIntentId.equals(payment.getStripePaymentIntent())) {
                log.error("Reserva {}: cobro duplicado ({}); hay que reembolsarlo desde Stripe",
                        payment.getBookingId(), paymentIntentId);
            }
            return;
        }
        payment.markHeld(paymentIntentId);
        bookings.markPaid(payment.getBookingId(), "Pago recibido en Stripe; retenido hasta la entrega");
    }

    private PaymentResponse toResponse(Booking booking, Payment payment, UUID viewerOrgId) {
        int amount = payment != null ? payment.getAmountCents() : booking.getPriceCents();
        int fee = payment != null ? payment.getFeeCents() : booking.getPlatformFeeCents();
        boolean canPay = settings.enabled() && booking.getShipperOrgId().equals(viewerOrgId)
                && (payment == null || payment.getStatus().isPayable())
                && booking.getStatus() != BookingStatus.CANCELLED && booking.getStatus() != BookingStatus.CLOSED;
        return new PaymentResponse(settings.enabled(), payment == null ? null : payment.getStatus(), amount, fee,
                amount - fee, canPay, payment == null ? null : payment.getHeldAt(),
                payment == null ? null : payment.getReleasedAt(), payment == null ? null : payment.getFailureReason());
    }
}
