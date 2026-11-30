package logistica.juncan.bookings;

import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.UUID;
import logistica.juncan.bookings.BookingDtos.BookingEventResponse;
import logistica.juncan.bookings.BookingDtos.BookingResponse;
import logistica.juncan.bookings.BookingDtos.BookingShipmentResponse;
import logistica.juncan.bookings.BookingDtos.BookingStopResponse;
import logistica.juncan.bookings.BookingDtos.BookingTripResponse;
import logistica.juncan.bookings.BookingDtos.PartyResponse;
import logistica.juncan.bookings.BookingDtos.ProofResponse;
import logistica.juncan.fleet.VehicleService;
import logistica.juncan.organizations.CurrentUserService;
import logistica.juncan.organizations.OrganizationService;
import logistica.juncan.organizations.User;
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
 * <p>El cobro con Stripe (E9-1, E9-2) y la aceptación expresa de las condiciones (E9-3) van
 * aparte: hoy la reserva guarda la versión de condiciones configurada
 * ({@code juncan.bookings.terms-version}) y una comisión porcentual
 * ({@code juncan.bookings.platform-fee-percent}).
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
    private final TripService trips;
    private final ShipmentService shipments;
    private final OrganizationService organizations;
    private final VehicleService vehicles;
    private final CurrentUserService currentUser;
    private final EntityManager entityManager;
    private final ApplicationEventPublisher publisher;
    private final int feePercent;
    private final String termsVersion;

    public BookingService(BookingRepository bookings, BookingEventRepository events, DeliveryProofRepository proofs,
            TripService trips,
            ShipmentService shipments, OrganizationService organizations, VehicleService vehicles,
            CurrentUserService currentUser, EntityManager entityManager, ApplicationEventPublisher publisher,
            @Value("${juncan.bookings.platform-fee-percent:0}") int feePercent,
            @Value("${juncan.bookings.terms-version:borrador}") String termsVersion) {
        this.bookings = bookings;
        this.events = events;
        this.proofs = proofs;
        this.trips = trips;
        this.shipments = shipments;
        this.organizations = organizations;
        this.vehicles = vehicles;
        this.currentUser = currentUser;
        this.entityManager = entityManager;
        this.publisher = publisher;
        this.feePercent = feePercent;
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
        int fee = Math.toIntExact((long) c.priceCents() * feePercent / 100);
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
        BookingStatus from = booking.getStatus();
        booking.changeStatus(target);
        events.save(new BookingEvent(booking.getId(), from, target, currentUser.currentUserId(), note));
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
                                GeoPoint.from(p.getLocation()), p.getCreatedAt()))
                        .toList());
    }

    private PartyResponse party(UUID orgId) {
        return new PartyResponse(orgId, organizations.get(orgId).getLegalName());
    }

    private static BookingStopResponse stop(TripStop s) {
        return new BookingStopResponse(s.getId(), s.getKind(), GeoPoint.from(s.getLocation()), s.getAddress(),
                s.getWindowStart(), s.getWindowEnd(), s.getArrivedAt(), s.getDepartedAt());
    }
}
