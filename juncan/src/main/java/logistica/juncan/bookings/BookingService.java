package logistica.juncan.bookings;

import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import logistica.juncan.bookings.BookingDtos.BookingEventResponse;
import logistica.juncan.bookings.BookingDtos.BookingResponse;
import logistica.juncan.bookings.BookingDtos.BookingShipmentResponse;
import logistica.juncan.bookings.BookingDtos.BookingStopResponse;
import logistica.juncan.bookings.BookingDtos.BookingTripResponse;
import logistica.juncan.bookings.BookingDtos.CancellationResponse;
import logistica.juncan.bookings.BookingDtos.PartyResponse;
import logistica.juncan.bookings.BookingDtos.ProofResponse;
import logistica.juncan.fleet.VehicleService;
import logistica.juncan.organizations.CurrentUserService;
import logistica.juncan.organizations.OrganizationService;
import logistica.juncan.organizations.User;
import logistica.juncan.settings.Setting;
import logistica.juncan.settings.SettingsService;
import logistica.juncan.shared.BusinessRuleException;
import logistica.juncan.shared.ForbiddenException;
import logistica.juncan.shared.GeoPoint;
import logistica.juncan.shared.NotFoundException;
import logistica.juncan.shipments.Shipment;
import logistica.juncan.shipments.ShipmentService;
import logistica.juncan.trips.Trip;
import logistica.juncan.trips.TripLoad;
import logistica.juncan.trips.TripService;
import logistica.juncan.trips.TripStop;
import logistica.juncan.trips.TripService.BookedPlace;
import logistica.juncan.trips.TripService.BookingLoad;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reservas (E9). Una reserva nace al aceptar una oferta ({@link #confirm}, el
 * {@code confirmBooking} del modelo de datos) y solo la ven sus dos empresas: para cualquier
 * otra no existe ({@code 404}).
 *
 * <p>La reserva guarda la versión de condiciones configurada ({@code juncan.bookings.terms-version})
 * y la comisión de la plataforma, un porcentaje del precio pactado a cargo del transportista
 * (ajuste del operador {@code bookingFeePercent}, 5 % por defecto). El cobro con Stripe vive en el
 * módulo {@code payments}, que pasa la reserva a {@code paid} con {@link #markPaid} y escucha
 * {@link BookingStatusChanged} para transferir al transportista tras la entrega. La aceptación
 * expresa de las condiciones (E9-3) va aparte.
 */
@Service
@Transactional(readOnly = true)
public class BookingService {

    /** Datos de la oferta aceptada con los que se crea la reserva. */
    public record ConfirmBooking(UUID matchId, UUID offerId, UUID tripId, UUID shipmentId, UUID carrierOrgId,
            UUID shipperOrgId, int priceCents) {
    }

    private final BookingRepository bookings;
    private final BookingEventRepository events;
    private final DeliveryProofRepository proofs;
    private final IncidentRepository incidents;
    private final SettingsService settings;
    private final TripService trips;
    private final ShipmentService shipments;
    private final OrganizationService organizations;
    private final VehicleService vehicles;
    private final CurrentUserService currentUser;
    private final EntityManager entityManager;
    private final ApplicationEventPublisher publisher;
    private final String termsVersion;

    public BookingService(BookingRepository bookings, BookingEventRepository events, DeliveryProofRepository proofs,
            IncidentRepository incidents, SettingsService settings, TripService trips,
            ShipmentService shipments, OrganizationService organizations, VehicleService vehicles,
            CurrentUserService currentUser, EntityManager entityManager, ApplicationEventPublisher publisher,
            @Value("${juncan.bookings.terms-version:borrador}") String termsVersion) {
        this.bookings = bookings;
        this.events = events;
        this.proofs = proofs;
        this.incidents = incidents;
        this.settings = settings;
        this.trips = trips;
        this.shipments = shipments;
        this.organizations = organizations;
        this.vehicles = vehicles;
        this.currentUser = currentUser;
        this.entityManager = entityManager;
        this.publisher = publisher;
        this.termsVersion = termsVersion;
    }

    /**
     * Crea la reserva de una oferta aceptada, en la misma transacción que la aceptación: pasa la
     * mercancía a {@code booked}, guarda la reserva y su primer evento e inserta en el viaje las
     * paradas de recogida y entrega con su carga ({@link TripService#addBookingLoad}, que bloquea
     * el viaje y comprueba la capacidad). Si algo falla, no se acepta la oferta.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Booking confirm(ConfirmBooking c) {
        Shipment shipment = shipments.markBooked(c.shipmentId());
        int fee = platformFeeCents(c.priceCents());
        Booking booking = bookings.saveAndFlush(new Booking(c.matchId(), c.offerId(), c.tripId(), c.shipmentId(),
                c.carrierOrgId(), c.shipperOrgId(), c.priceCents(), fee, termsVersion));
        events.save(new BookingEvent(booking.getId(), null, BookingStatus.CONFIRMED, currentUser.currentUserId(),
                "Oferta aceptada"));

        trips.addBookingLoad(c.tripId(), new BookingLoad(booking.getId(),
                new BookedPlace(shipment.getPickupLocation(), shipment.getPickupAddress(), shipment.getPickupFrom(),
                        shipment.getPickupTo()),
                new BookedPlace(shipment.getDropoffLocation(), shipment.getDropoffAddress(),
                        shipment.getDropoffFrom(), shipment.getDropoffTo()),
                shipment.getTotalPositions(), shipment.getTotalWeightKg(), shipment.getTotalVolumeM3()));
        // confirmed_at lo rellena la base de datos
        entityManager.refresh(booking);
        return booking;
    }

    /** Comisión de la plataforma en céntimos: el porcentaje vigente del precio, redondeado al céntimo. */
    int platformFeeCents(int priceCents) {
        return BigDecimal.valueOf(priceCents).multiply(settings.decimal(Setting.BOOKING_FEE_PERCENT))
                .divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP).intValueExact();
    }

    /**
     * Reserva de una de sus partes, para otros módulos (p. ej. el cobro); si la empresa no es
     * parte, {@code 404}.
     */
    public Booking getForParty(UUID orgId, UUID bookingId) {
        return requireParty(orgId, bookingId);
    }

    /** Reserva por id, sin comprobar permisos: solo para procesos internos (webhooks de Stripe). */
    public Booking getInternal(UUID bookingId) {
        return bookings.findById(bookingId).orElseThrow(() -> new NotFoundException("Reserva", bookingId));
    }

    /**
     * El pago del cargador ha llegado (webhook de Stripe, E9-2): pasa la reserva de
     * {@code confirmed} a {@code paid}. Si la operación ya avanzó (se recogió sin esperar al pago),
     * solo se anota en el historial, sin retroceder el estado.
     */
    @Transactional
    public void markPaid(UUID bookingId, String note) {
        Booking booking = bookings.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new NotFoundException("Reserva", bookingId));
        if (booking.getStatus().canChangeTo(BookingStatus.PAID)) {
            changeStatus(booking, BookingStatus.PAID, note, null);
        } else {
            events.save(new BookingEvent(booking.getId(), booking.getStatus(), booking.getStatus(), null, note));
        }
    }

    /**
     * Cancela una reserva antes de la recogida (E9-4). Puede hacerlo cualquiera de las dos partes;
     * la penalización sale de {@link CancellationPolicy} y se guarda en la reserva. Libera la
     * capacidad del viaje (quita la carga y sus paradas), vuelve a abrir la mercancía y publica
     * {@link BookingStatusChanged}: la coincidencia pasa a {@code rejected} y, tras el commit, el
     * módulo de pagos reembolsa al cargador.
     */
    @Transactional
    public BookingResponse cancel(UUID orgId, UUID bookingId, String reason) {
        Booking booking = bookings.findByIdForUpdate(bookingId)
                .filter(b -> b.involves(orgId))
                .orElseThrow(() -> new NotFoundException("Reserva", bookingId));
        BookingStatus from = booking.getStatus();
        if (!from.canChangeTo(BookingStatus.CANCELLED)) {
            throw new BusinessRuleException(from == BookingStatus.CANCELLED ? "La reserva ya está cancelada"
                    : "La mercancía ya se ha recogido: si hay un problema, abre una incidencia");
        }
        Shipment shipment = shipments.findByIds(List.of(booking.getShipmentId())).getFirst();
        boolean byCarrier = booking.getCarrierOrgId().equals(orgId);
        int fee = settings.cancellationPolicy().feeCents(booking.getPriceCents(), shipment.getPickupFrom(), byCarrier,
                OffsetDateTime.now(ZoneOffset.UTC));
        String why = reason == null || reason.isBlank() ? null : reason.strip();
        booking.cancel(orgId, why, fee);

        StringBuilder note = new StringBuilder(byCarrier ? "Cancelada por el transportista" : "Cancelada por el cargador");
        if (fee > 0) {
            note.append(" fuera de plazo; penalización de ").append(euros(fee));
        }
        if (why != null) {
            note.append(": ").append(why);
        }
        events.save(new BookingEvent(booking.getId(), from, BookingStatus.CANCELLED, currentUser.currentUserId(),
                note.toString()));
        publisher.publishEvent(new BookingStatusChanged(booking.getId(), from, BookingStatus.CANCELLED));

        trips.removeBookingLoad(booking.getTripId(), booking.getId());
        shipments.markBookingCancelled(booking.getShipmentId());
        return toResponse(booking, orgId);
    }

    /** Importe en euros para el historial, p. ej. {@code 38,00 €}. */
    static String euros(int cents) {
        return "%d,%02d €".formatted(cents / 100, cents % 100);
    }

    /** Reserva nacida de una coincidencia, si ya se aceptó una oferta (para el chat). */
    public java.util.Optional<Booking> findByMatch(UUID matchId) {
        return bookings.findFirstByMatchIdOrderByConfirmedAtDesc(matchId);
    }

    /** Reservas de la empresa (como transportista o cargador), filtrables por estado y coincidencia. */
    public List<BookingResponse> findByParty(UUID orgId, BookingStatus status, UUID matchId) {
        return bookings.findByParty(orgId).stream()
                .filter(b -> status == null || b.getStatus() == status)
                .filter(b -> matchId == null || b.getMatchId().equals(matchId))
                .map(b -> toResponse(b, orgId))
                .toList();
    }

    public BookingResponse get(UUID orgId, UUID bookingId) {
        return toResponse(requireParty(orgId, bookingId), orgId);
    }

    /** Reserva en la que la empresa es una de las dos partes; si no, {@code 404}. */
    Booking requireParty(UUID orgId, UUID bookingId) {
        return bookings.findById(bookingId)
                .filter(b -> b.involves(orgId))
                .orElseThrow(() -> new NotFoundException("Reserva", bookingId));
    }

    /**
     * Reserva bloqueada para un cambio que solo hace el transportista (recogida, entrega,
     * seguimiento): {@code 404} si la empresa no es parte y {@code 403} si es el cargador.
     */
    Booking requireCarrierForUpdate(UUID orgId, UUID bookingId) {
        Booking booking = bookings.findByIdForUpdate(bookingId)
                .filter(b -> b.involves(orgId))
                .orElseThrow(() -> new NotFoundException("Reserva", bookingId));
        if (!booking.getCarrierOrgId().equals(orgId)) {
            throw new ForbiddenException("Solo el transportista puede registrar la operación");
        }
        return booking;
    }

    /**
     * Único punto por el que cambia el estado de una reserva: valida la transición, guarda el
     * evento en el historial y publica {@link BookingStatusChanged}.
     */
    void changeStatus(Booking booking, BookingStatus target, String note) {
        changeStatus(booking, target, note, currentUser.currentUserId());
    }

    /** {@code actorId} nulo: cambio que no hace un usuario (webhook de Stripe). */
    private void changeStatus(Booking booking, BookingStatus target, String note, UUID actorId) {
        BookingStatus from = booking.getStatus();
        booking.changeStatus(target);
        events.save(new BookingEvent(booking.getId(), from, target, actorId, note));
        publisher.publishEvent(new BookingStatusChanged(booking.getId(), from, target));
    }

    /** Junta la reserva con su viaje, mercancía y paradas (la transacción abarca las cargas perezosas). */
    private BookingResponse toResponse(Booking b, UUID viewerOrgId) {
        Trip trip = trips.findByIds(List.of(b.getTripId())).getFirst();
        Shipment shipment = shipments.findByIds(List.of(b.getShipmentId())).getFirst();
        TripLoad load = trip.getLoads().stream().filter(l -> b.getId().equals(l.getBookingId())).findFirst()
                .orElse(null);
        String plate = vehicles.getOwned(trip.getOrgId(), trip.getVehicleId()).getPlate();
        String driver = trip.getDriverId() == null ? null
                : organizations.findUser(trip.getDriverId()).map(User::getFullName).orElse(null);
        return new BookingResponse(b.getId(), b.getMatchId(), b.getOfferId(), b.getStatus(),
                b.getCarrierOrgId().equals(viewerOrgId) ? "carrier" : "shipper",
                b.getPriceCents(), b.getPlatformFeeCents(), b.getTermsVersion(), b.getConfirmedAt(),
                party(b.getCarrierOrgId()), party(b.getShipperOrgId()),
                new BookingTripResponse(trip.getId(), trip.getStatus(), trip.getDepartureAt(), plate, driver),
                new BookingShipmentResponse(shipment.getId(), shipment.getTotalPositions(),
                        shipment.getTotalWeightKg(), shipment.getTotalVolumeM3(), shipment.getNotes()),
                load == null ? null : stop(load.getPickupStop()),
                load == null ? null : stop(load.getDropoffStop()),
                events.findByBookingIdOrderByCreatedAtAscIdAsc(b.getId()).stream()
                        .map(e -> new BookingEventResponse(e.getFromStatus(), e.getToStatus(), e.getNote(),
                                e.getCreatedAt()))
                        .toList(),
                proofs.findByBookingIdOrderByCreatedAtAsc(b.getId()).stream()
                        .map(p -> new ProofResponse(p.getId(), p.getStage(), p.getReceiverName(), p.getRemarks(),
                                p.getPhotoPaths().size(), p.getSignaturePath() != null,
                                GeoPoint.from(p.getLocation()), p.getRecordedAt(), p.getCreatedAt()))
                        .toList(),
                cancellation(b, shipment, viewerOrgId),
                incidents.findByBookingIdOrderByCreatedAtAsc(b.getId()).stream()
                        .map(i -> IncidentService.toResponse(i, b))
                        .toList());
    }

    private CancellationResponse cancellation(Booking b, Shipment shipment, UUID viewerOrgId) {
        boolean viewerIsCarrier = b.getCarrierOrgId().equals(viewerOrgId);
        if (b.getStatus() == BookingStatus.CANCELLED) {
            return new CancellationResponse(false, b.getCancellationFeeCents(), null, b.getCancelledAt(),
                    b.getCarrierOrgId().equals(b.getCancelledByOrgId()) ? "carrier" : "shipper",
                    b.getCancellationReason());
        }
        boolean canCancel = b.getStatus().canChangeTo(BookingStatus.CANCELLED);
        CancellationPolicy cancellationPolicy = settings.cancellationPolicy();
        int fee = canCancel ? cancellationPolicy.feeCents(b.getPriceCents(), shipment.getPickupFrom(),
                viewerIsCarrier, OffsetDateTime.now(ZoneOffset.UTC)) : 0;
        return new CancellationResponse(canCancel, fee,
                viewerIsCarrier ? null : cancellationPolicy.freeUntil(shipment.getPickupFrom()), null, null, null);
    }

    PartyResponse party(UUID orgId) {
        return new PartyResponse(orgId, organizations.get(orgId).getLegalName());
    }

    private static BookingStopResponse stop(TripStop s) {
        return new BookingStopResponse(s.getId(), s.getKind(), GeoPoint.from(s.getLocation()), s.getAddress(),
                s.getWindowStart(), s.getWindowEnd(), s.getArrivedAt(), s.getDepartedAt());
    }
}
