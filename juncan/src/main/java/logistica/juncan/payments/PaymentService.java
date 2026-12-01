package logistica.juncan.payments;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import logistica.juncan.bookings.Booking;
import logistica.juncan.bookings.BookingService;
import logistica.juncan.bookings.BookingStatus;
import logistica.juncan.bookings.IncidentOutcome;
import logistica.juncan.bookings.IncidentResolved;
import logistica.juncan.bookings.IncidentService;
import logistica.juncan.payments.PaymentDtos.PaymentResponse;
import logistica.juncan.payments.StripeApi.CheckoutRequest;
import logistica.juncan.payments.StripeApi.CheckoutSession;
import logistica.juncan.payments.StripeApi.CheckoutSessionState;
import logistica.juncan.payments.StripeApi.RefundRequest;
import logistica.juncan.payments.StripeApi.TransferRequest;
import logistica.juncan.settings.Setting;
import logistica.juncan.settings.SettingsService;
import logistica.juncan.shared.BusinessRuleException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cobro de una reserva (E9-2) con Stripe y <em>separate charges and transfers</em>:
 * <ol>
 *   <li>El cargador paga el precio pactado en Stripe Checkout ({@link #checkout}).</li>
 *   <li>El webhook confirma el cobro: el pago pasa a {@code held} y la reserva a {@code paid}.
 *       Stripe retiene el dinero; la plataforma nunca lo custodia en una cuenta propia.</li>
 *   <li>Al llegar la reserva a {@code delivered} (prueba de entrega) se programa la
 *       transferencia al transportista del precio menos la comisión ({@link #scheduleRelease}):
 *       sale pasado el retraso que fija el operador (24 h por defecto, para dar margen a una
 *       incidencia) con {@link PaymentReleaseScheduler}; la comisión se queda en el saldo de la
 *       plataforma.</li>
 * </ol>
 * Una incidencia abierta (E11-4) retiene la transferencia hasta que el operador la resuelve. Si
 * la reserva se cancela (E9-4) o el operador resuelve una incidencia con reembolso, se devuelve
 * al cargador lo pagado menos la penalización por cancelación tardía, que se transfiere al
 * transportista ({@link #refund}).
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
    private final IncidentService incidents;
    private final ApplicationEventPublisher publisher;
    private final SettingsService platformSettings;

    public PaymentService(StripeSettings settings, StripeApi stripe, PaymentRepository payments,
            BookingService bookings, PayoutAccountService payoutAccounts, IncidentService incidents,
            SettingsService platformSettings, ApplicationEventPublisher publisher) {
        this.platformSettings = platformSettings;
        this.incidents = incidents;
        this.publisher = publisher;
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
        if (!booking.getStatus().isActive()) {
            throw new BusinessRuleException("La reserva está %s".formatted(
                    booking.getStatus() == BookingStatus.CANCELLED ? "cancelada" : "cerrada"));
        }
        Payment payment = payments.findByBookingIdForUpdate(bookingId)
                .orElseGet(() -> payments.saveAndFlush(new Payment(bookingId, booking.getPriceCents(),
                        booking.getPlatformFeeCents())));
        if (!payment.getStatus().isPayable()) {
            throw new BusinessRuleException("La reserva ya está pagada");
        }
        if (incidents.hasRefundDecision(bookingId)) {
            throw new BusinessRuleException("El operador ha resuelto una incidencia con reembolso: no hay nada que pagar");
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
     * Tras la entrega, programa la transferencia al transportista para dentro del retraso
     * configurado ({@code payoutDelayHours}); con 0 horas, transfiere ya. Sin pago retenido no
     * hace nada.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void scheduleRelease(UUID bookingId) {
        Optional<Payment> found = payments.findByBookingIdForUpdate(bookingId);
        if (found.isEmpty() || found.get().getStatus() != PaymentStatus.HELD) {
            log.info("Reserva {} entregada sin pago retenido: no hay nada que transferir", bookingId);
            return;
        }
        int hours = platformSettings.integer(Setting.PAYOUT_DELAY_HOURS);
        if (hours == 0) {
            release(bookingId);
            return;
        }
        OffsetDateTime at = OffsetDateTime.now(ZoneOffset.UTC).plusHours(hours);
        found.get().scheduleRelease(at);
        log.info("Reserva {}: transferencia al transportista programada para {}", bookingId, at);
    }

    /** Reservas cuya transferencia programada ya toca ({@link PaymentReleaseScheduler}). */
    public List<UUID> dueForRelease(OffsetDateTime now) {
        return payments.findBookingsDueForRelease(now);
    }

    /**
     * Transfiere al transportista su parte de un pago retenido. La lanza
     * {@link PaymentReleaseScheduler} cuando pasa el retraso tras la entrega y, si Stripe falló,
     * el operador la reintenta (sin esperar al retraso). Sin pago retenido (pagos desactivados o
     * el cargador no pagó) no hace nada.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void release(UUID bookingId) {
        Optional<Payment> found = payments.findByBookingIdForUpdate(bookingId);
        if (found.isEmpty() || found.get().getStatus() != PaymentStatus.HELD) {
            log.info("Reserva {} entregada sin pago retenido: no hay nada que transferir", bookingId);
            return;
        }
        Payment payment = found.get();
        payment.clearReleaseSchedule();
        if (incidents.hasBlockingIncident(bookingId)) {
            payment.recordReleaseError("Transferencia retenida: hay una incidencia abierta");
            log.info("Reserva {}: transferencia retenida por una incidencia abierta", bookingId);
            return;
        }
        if (incidents.hasRefundDecision(bookingId)) {
            log.info("Reserva {}: el operador decidió reembolsar; no se transfiere", bookingId);
            return;
        }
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
            publisher.publishEvent(new PaymentReleased(bookingId, booking.getCarrierOrgId(),
                    payment.carrierAmountCents()));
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

    /**
     * Devuelve al cargador lo que le corresponde de una reserva cancelada (E9-4) o de una
     * incidencia resuelta con reembolso (E11-4). Se llama tras el commit; si Stripe falla, el
     * motivo queda en {@code failureReason} y el operador lo reintenta ({@link #retryRefund}).
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void refund(UUID bookingId) {
        payments.findByBookingIdForUpdate(bookingId)
                .ifPresent(p -> settleRefund(p, bookings.getInternal(bookingId)));
    }

    /** Reintento manual del reembolso (operador). */
    @Transactional
    public PaymentResponse retryRefund(UUID bookingId) {
        Booking booking = bookings.getInternal(bookingId);
        if (booking.getStatus() != BookingStatus.CANCELLED && !incidents.hasRefundDecision(bookingId)) {
            throw new BusinessRuleException("La reserva no está cancelada ni tiene un reembolso decidido");
        }
        Payment payment = payments.findByBookingIdForUpdate(bookingId)
                .orElseThrow(() -> new BusinessRuleException("La reserva no tiene pago"));
        settleRefund(payment, booking);
        return toResponse(booking, payment, null);
    }

    /**
     * Antes del commit de la resolución de una incidencia: un reembolso no es posible si el dinero
     * ya se transfirió al transportista (habría que revertir la transferencia desde Stripe).
     */
    void checkIncidentResolution(IncidentResolved event) {
        if (event.outcome() == IncidentOutcome.REFUND && payments.findByBookingId(event.bookingId())
                .filter(p -> p.getStatus() == PaymentStatus.RELEASED).isPresent()) {
            throw new BusinessRuleException(
                    "El pago ya se transfirió al transportista: el reembolso hay que tramitarlo desde el panel de Stripe");
        }
    }

    /**
     * Tras el commit de la resolución: reembolsa o, si la reserva ya está entregada, transfiere.
     * Transacción nueva propia: tras el commit ya no hay una a la que unirse.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    void applyIncidentResolution(IncidentResolved event) {
        if (event.outcome() == IncidentOutcome.REFUND) {
            refund(event.bookingId());
            return;
        }
        BookingStatus status = bookings.getInternal(event.bookingId()).getStatus();
        boolean waiting = payments.findByBookingId(event.bookingId()).map(Payment::getReleaseAfter)
                .filter(at -> at.isAfter(OffsetDateTime.now(ZoneOffset.UTC))).isPresent();
        if ((status == BookingStatus.DELIVERED || status == BookingStatus.CLOSED) && !waiting) {
            release(event.bookingId());
        }
    }

    /**
     * Reembolso sobre un pago ya bloqueado. Por partes, para poder reintentar lo que falte:
     * primero el reembolso al cargador y después la penalización al transportista.
     */
    private void settleRefund(Payment payment, Booking booking) {
        UUID bookingId = booking.getId();
        switch (payment.getStatus()) {
            case PENDING, FAILED -> {
                // Sin cobro: basta con que ya no se pueda pagar
                if (payment.getCheckoutUrl() != null && settings.enabled()) {
                    try {
                        stripe.expireCheckoutSession(payment.getStripeCheckoutSession());
                    } catch (PaymentProviderException e) {
                        log.warn("Reserva {}: no se pudo cerrar la sesión de Checkout", bookingId, e);
                    }
                }
                payment.clearCheckout();
                return;
            }
            case RELEASED -> {
                log.error("Reserva {}: hay que reembolsar un pago ya transferido; hacerlo desde Stripe", bookingId);
                return;
            }
            default -> {
                // HELD (nada hecho todavía) o REFUNDED (puede faltar la penalización)
            }
        }
        int compensation = booking.getStatus() == BookingStatus.CANCELLED
                ? Math.min(booking.getCancellationFeeCents(), payment.getAmountCents()) : 0;
        if (payment.getStatus() == PaymentStatus.HELD) {
            int amount = payment.getAmountCents() - compensation;
            if (amount > 0) {
                try {
                    String refund = stripe.createRefund(new RefundRequest(bookingId, payment.getId(),
                            payment.getStripePaymentIntent(), amount));
                    payment.markRefunded(refund, amount);
                    log.info("Reserva {}: reembolsados {} céntimos al cargador ({})", bookingId, amount, refund);
                } catch (PaymentProviderException e) {
                    payment.recordReleaseError(e.getMessage());
                    log.error("Reserva {}: falló el reembolso al cargador", bookingId, e);
                    return;
                }
            }
        }
        if (compensation > 0 && payment.getStripeTransferId() == null) {
            Optional<String> destination = payoutAccounts.destinationFor(booking.getCarrierOrgId());
            if (destination.isEmpty()) {
                payment.recordReleaseError(
                        "Falta transferir la penalización: el transportista no tiene la cuenta de cobros activa");
                return;
            }
            try {
                String transfer = stripe.createTransfer(new TransferRequest(bookingId, payment.getId(),
                        payment.getStripePaymentIntent(), destination.get(), compensation, settings.currency()));
                payment.markCompensated(transfer);
                log.info("Reserva {}: transferida la penalización de {} céntimos al transportista ({})", bookingId,
                        compensation, transfer);
            } catch (PaymentProviderException e) {
                payment.recordReleaseError("Falta transferir la penalización: " + e.getMessage());
                log.error("Reserva {}: falló la transferencia de la penalización", bookingId, e);
            }
        }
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
        payments.findByPaymentIntentForUpdate(paymentIntentId).ifPresent(Payment::markRefundedExternally);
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
        // Pagado cuando ya no tocaba (reserva cancelada o reembolso decidido): se devuelve
        Booking booking = bookings.getInternal(payment.getBookingId());
        if (booking.getStatus() == BookingStatus.CANCELLED || incidents.hasRefundDecision(booking.getId())) {
            settleRefund(payment, booking);
        }
    }

    private PaymentResponse toResponse(Booking booking, Payment payment, UUID viewerOrgId) {
        int amount = payment != null ? payment.getAmountCents() : booking.getPriceCents();
        int fee = payment != null ? payment.getFeeCents() : booking.getPlatformFeeCents();
        boolean canPay = settings.enabled() && booking.getShipperOrgId().equals(viewerOrgId)
                && (payment == null || payment.getStatus().isPayable())
                && booking.getStatus().isActive() && !incidents.hasRefundDecision(booking.getId());
        boolean blocked = payment != null && payment.getStatus() == PaymentStatus.HELD
                && incidents.hasBlockingIncident(booking.getId());
        return new PaymentResponse(settings.enabled(), payment == null ? null : payment.getStatus(), amount, fee,
                amount - fee, canPay, payment == null ? null : payment.getHeldAt(),
                payment == null ? null : payment.getReleasedAt(), payment == null ? null : payment.getReleaseAfter(),
                payment == null ? 0 : payment.getRefundedCents(),
                payment == null ? null : payment.getRefundedAt(), blocked,
                payment == null ? null : payment.getFailureReason());
    }
}
