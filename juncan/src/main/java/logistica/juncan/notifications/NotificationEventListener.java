package logistica.juncan.notifications;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import logistica.juncan.bookings.Booking;
import logistica.juncan.bookings.BookingService;
import logistica.juncan.bookings.BookingStatusChanged;
import logistica.juncan.bookings.IncidentOpened;
import logistica.juncan.bookings.IncidentOutcome;
import logistica.juncan.bookings.IncidentResolved;
import logistica.juncan.matching.ManualMatchCreated;
import logistica.juncan.chat.ChatMessagePosted;
import logistica.juncan.matching.OfferEvent;
import logistica.juncan.organizations.OrganizationService;
import logistica.juncan.payments.PaymentReleased;
import logistica.juncan.shipments.Shipment;
import logistica.juncan.shipments.ShipmentService;
import logistica.juncan.trips.TripDriverAssigned;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Convierte los eventos de negocio en avisos para la otra parte (E10-2): ofertas y
 * contraofertas, reserva confirmada o cancelada, pago recibido, recogida, entrega, transferencia
 * al transportista, incidencias, coincidencias manuales del operador, mensajes del chat y, al
 * conductor, la asignación de un viaje. Se ejecuta tras confirmarse cada cambio; si algo falla al
 * avisar, se registra y la operación sigue hecha.
 */
@Component
class NotificationEventListener {

    private static final Logger log = LoggerFactory.getLogger(NotificationEventListener.class);
    private static final int CHAT_PREVIEW = 140;
    /** Hora peninsular: el MVP es España y los avisos no conocen la zona de cada persona. */
    private static final DateTimeFormatter DEPARTURE = DateTimeFormatter
            .ofPattern("EEEE d 'de' MMMM 'a las' HH:mm", Locale.forLanguageTag("es-ES"))
            .withZone(ZoneId.of("Europe/Madrid"));

    private final Notifier notifier;
    private final OrganizationService organizations;
    private final BookingService bookings;
    private final ShipmentService shipments;

    NotificationEventListener(Notifier notifier, OrganizationService organizations, BookingService bookings,
            ShipmentService shipments) {
        this.notifier = notifier;
        this.organizations = organizations;
        this.bookings = bookings;
        this.shipments = shipments;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void onOffer(OfferEvent e) {
        safely("oferta " + e.offerId(), () -> {
            String maker = name(e.madeByOrgId());
            UUID other = e.counterpartOf(e.madeByOrgId());
            String route = route(e.pickupAddress(), e.dropoffAddress());
            String amount = euros(e.amountCents());
            switch (e.type()) {
                case MADE, COUNTERED -> notifier.notifyOrganization(other, NotificationKind.OFFER_RECEIVED,
                        (e.type() == OfferEvent.Type.COUNTERED ? "Contraoferta: " : "Nueva oferta: ") + amount,
                        "%s te propone %s por la carga %s.".formatted(maker, amount, route),
                        matchLink(other, e.carrierOrgId(), e.matchId(), e.tripId(), e.shipmentId()));
                case ACCEPTED -> notifier.notifyOrganization(e.madeByOrgId(), NotificationKind.OFFER_ACCEPTED,
                        "Oferta aceptada: reserva confirmada",
                        "%s ha aceptado tu oferta de %s por la carga %s. La reserva está confirmada."
                                .formatted(name(other), amount, route),
                        "/operaciones/" + e.bookingId());
                case REJECTED -> notifier.notifyOrganization(e.madeByOrgId(), NotificationKind.OFFER_REJECTED,
                        "Oferta rechazada",
                        "%s ha rechazado tu oferta de %s por la carga %s. Puedes enviar otra."
                                .formatted(name(other), amount, route),
                        matchLink(e.madeByOrgId(), e.carrierOrgId(), e.matchId(), e.tripId(), e.shipmentId()));
            }
        });
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void onBookingStatus(BookingStatusChanged e) {
        safely("reserva " + e.bookingId(), () -> {
            Booking b = bookings.getInternal(e.bookingId());
            String route = route(b);
            String link = "/operaciones/" + b.getId();
            switch (e.to()) {
                case PAID -> notifier.notifyOrganization(b.getCarrierOrgId(), NotificationKind.BOOKING_PAID,
                        "Reserva pagada",
                        "%s ha pagado %s por la carga %s. El importe queda retenido hasta la entrega."
                                .formatted(name(b.getShipperOrgId()), euros(b.getPriceCents()), route), link);
                case PICKED_UP -> notifier.notifyOrganization(b.getShipperOrgId(), NotificationKind.BOOKING_PICKED_UP,
                        "Mercancía recogida",
                        "%s ha recogido tu mercancía (%s).".formatted(name(b.getCarrierOrgId()), route), link);
                case DELIVERED -> notifier.notifyOrganization(b.getShipperOrgId(), NotificationKind.BOOKING_DELIVERED,
                        "Mercancía entregada",
                        "%s ha entregado tu mercancía (%s). Tienes la prueba de entrega en la operación."
                                .formatted(name(b.getCarrierOrgId()), route), link);
                case CANCELLED -> {
                    UUID other = b.getCarrierOrgId().equals(b.getCancelledByOrgId())
                            ? b.getShipperOrgId() : b.getCarrierOrgId();
                    notifier.notifyOrganization(other, NotificationKind.BOOKING_CANCELLED, "Reserva cancelada",
                            "%s ha cancelado la reserva de la carga %s.%s".formatted(
                                    name(b.getCancelledByOrgId()), route,
                                    b.getCancellationReason() == null ? "" : " Motivo: " + b.getCancellationReason()),
                            link);
                }
                default -> {
                }
            }
        });
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void onIncidentOpened(IncidentOpened e) {
        safely("incidencia " + e.incidentId(), () -> {
            Booking b = bookings.getInternal(e.bookingId());
            UUID other = b.getCarrierOrgId().equals(e.openedByOrgId()) ? b.getShipperOrgId() : b.getCarrierOrgId();
            notifier.notifyOrganization(other, NotificationKind.INCIDENT_OPENED,
                    "Incidencia abierta: " + e.kind().label(),
                    "%s ha abierto una incidencia en la carga %s (%s). El operador de JunCan la revisará."
                            .formatted(name(e.openedByOrgId()), route(b), e.kind().label().toLowerCase()),
                    "/operaciones/" + b.getId());
        });
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void onIncidentResolved(IncidentResolved e) {
        safely("incidencia " + e.incidentId(), () -> {
            Booking b = bookings.getInternal(e.bookingId());
            String decision = e.outcome() == IncidentOutcome.REFUND
                    ? "se reembolsa el pago al cargador" : "sigue el cobro del transportista";
            for (UUID org : List.of(b.getCarrierOrgId(), b.getShipperOrgId())) {
                notifier.notifyOrganization(org, NotificationKind.INCIDENT_RESOLVED, "Incidencia resuelta",
                        "El operador de JunCan ha resuelto la incidencia de la carga %s: %s."
                                .formatted(route(b), decision),
                        "/operaciones/" + b.getId());
            }
        });
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void onManualMatch(ManualMatchCreated e) {
        safely("coincidencia " + e.matchId(), () -> {
            String route = route(e.pickupAddress(), e.dropoffAddress());
            for (UUID org : List.of(e.carrierOrgId(), e.shipperOrgId())) {
                notifier.notifyOrganization(org, NotificationKind.MATCH_PROPOSED, "JunCan te propone una coincidencia",
                        "Hemos encontrado %s para la carga %s. Revísala y envía una oferta."
                                .formatted(org.equals(e.carrierOrgId()) ? "una mercancía" : "un camión", route),
                        matchLink(org, e.carrierOrgId(), e.matchId(), e.tripId(), e.shipmentId()));
            }
        });
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void onPaymentReleased(PaymentReleased e) {
        safely("transferencia " + e.bookingId(), () -> {
            Booking b = bookings.getInternal(e.bookingId());
            notifier.notifyOrganization(e.carrierOrgId(), NotificationKind.PAYMENT_RELEASED, "Pago transferido",
                    "Te hemos transferido %s por la carga %s.".formatted(euros(e.carrierAmountCents()), route(b)),
                    "/operaciones/" + b.getId());
        });
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void onChatMessage(ChatMessagePosted e) {
        safely("mensaje " + e.message().id(), () -> {
            String text = e.message().body();
            String preview = text.length() <= CHAT_PREVIEW ? text : text.substring(0, CHAT_PREVIEW - 1) + "…";
            notifier.notifyOrganization(e.recipientOrgId(), NotificationKind.CHAT_MESSAGE,
                    "Mensaje de " + e.senderOrgName(), e.message().senderName() + ": " + preview,
                    matchLink(e.recipientOrgId(), e.carrierOrgId(), e.message().matchId(), e.tripId(),
                            e.shipmentId()));
        });
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void onTripDriverAssigned(TripDriverAssigned e) {
        if (e.driverId().equals(e.assignedBy())) {
            return; // quien se asigna a sí mismo ya lo sabe
        }
        safely("asignación del viaje " + e.tripId(), () -> notifier.notifyUser(e.driverId(), e.orgId(),
                NotificationKind.TRIP_ASSIGNED, "Te han asignado un viaje",
                "%s te ha asignado el viaje %s, con salida el %s.".formatted(name(e.orgId()),
                        route(e.originAddress(), e.destinationAddress()), DEPARTURE.format(e.departureAt())),
                "/viajes/" + e.tripId()));
    }

    /** La web abre una coincidencia desde el viaje (transportista) o desde la mercancía (cargador). */
    private static String matchLink(UUID recipientOrgId, UUID carrierOrgId, UUID matchId, UUID tripId,
            UUID shipmentId) {
        return recipientOrgId.equals(carrierOrgId)
                ? "/coincidencias/%s?viaje=%s".formatted(matchId, tripId)
                : "/coincidencias/%s?envio=%s".formatted(matchId, shipmentId);
    }

    private String route(Booking b) {
        Shipment s = shipments.findByIds(List.of(b.getShipmentId())).getFirst();
        return route(s.getPickupAddress(), s.getDropoffAddress());
    }

    private static String route(String from, String to) {
        return "%s → %s".formatted(from, to);
    }

    private String name(UUID orgId) {
        return organizations.get(orgId).getLegalName();
    }

    static String euros(long cents) {
        return NumberFormat.getCurrencyInstance(Locale.forLanguageTag("es-ES")).format(BigDecimal.valueOf(cents, 2));
    }

    private static void safely(String what, Runnable action) {
        try {
            action.run();
        } catch (RuntimeException ex) {
            log.error("No se pudo avisar de {}", what, ex);
        }
    }
}
