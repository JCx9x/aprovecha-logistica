package logistica.juncan.matching;

import jakarta.persistence.EntityManager;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import logistica.juncan.bookings.BookingService;
import logistica.juncan.bookings.BookingService.ConfirmBooking;
import logistica.juncan.matching.OfferDtos.CreateOfferRequest;
import logistica.juncan.organizations.CurrentUserService;
import logistica.juncan.payments.PayoutAccountService;
import logistica.juncan.shared.BusinessRuleException;
import logistica.juncan.shared.NotFoundException;
import logistica.juncan.shipments.Shipment;
import logistica.juncan.shipments.ShipmentService;
import logistica.juncan.shipments.ShipmentStatus;
import logistica.juncan.trips.Trip;
import logistica.juncan.trips.TripService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Negociación del precio de una coincidencia (E8-2). Solo participan las dos empresas de la
 * coincidencia (la del viaje y la de la mercancía); para cualquier otra, la coincidencia no existe.
 *
 * <p>Reglas: como mucho una oferta pendiente por coincidencia; ofertar cuando la otra parte tiene
 * una pendiente la marca como {@code countered}; solo la otra parte acepta o rechaza; quien ofertó
 * puede retirarla. Las ofertas caducadas se marcan {@code expired} al tocar la negociación.
 * Aceptar deja la coincidencia en {@code accepted} y crea la reserva ({@link BookingService#confirm});
 * con los pagos activos, exige que el transportista tenga la cuenta de cobros activa (E9-1).
 */
@Service
public class OfferService {

    public static final int DEFAULT_EXPIRY_HOURS = 48;

    private final OfferRepository offers;
    private final MatchRepository matches;
    private final TripService trips;
    private final ShipmentService shipments;
    private final CurrentUserService currentUser;
    private final EntityManager entityManager;
    private final BookingService bookings;
    private final PayoutAccountService payoutAccounts;
    private final ApplicationEventPublisher publisher;

    public OfferService(OfferRepository offers, MatchRepository matches, TripService trips,
            ShipmentService shipments, CurrentUserService currentUser, EntityManager entityManager,
            BookingService bookings, PayoutAccountService payoutAccounts, ApplicationEventPublisher publisher) {
        this.publisher = publisher;
        this.bookings = bookings;
        this.payoutAccounts = payoutAccounts;
        this.offers = offers;
        this.matches = matches;
        this.trips = trips;
        this.shipments = shipments;
        this.currentUser = currentUser;
        this.entityManager = entityManager;
    }

    /** Coincidencia con las dos partes resueltas. */
    private record Negotiation(Match match, Trip trip, Shipment shipment) {
        boolean involves(UUID orgId) {
            return trip.getOrgId().equals(orgId) || shipment.getOrgId().equals(orgId);
        }
    }

    @Transactional
    public List<Offer> list(UUID orgId, UUID matchId) {
        offers.expirePending(matchId);
        negotiation(orgId, matchId, false);
        return offers.findByMatchIdOrderByCreatedAt(matchId);
    }

    @Transactional
    public Offer make(UUID orgId, UUID matchId, CreateOfferRequest request) {
        offers.expirePending(matchId);
        Negotiation n = negotiation(orgId, matchId, true);
        requireOpen(n);

        Optional<Offer> pending = offers.findByMatchIdAndStatus(matchId, OfferStatus.PENDING);
        if (pending.isPresent()) {
            if (pending.get().getMadeByOrg().equals(orgId)) {
                throw new BusinessRuleException("Ya tienes una oferta pendiente: retírala antes de hacer otra");
            }
            pending.get().changeStatus(OfferStatus.COUNTERED);
            offers.flush();
        }

        int hours = request.expiresInHours() != null ? request.expiresInHours() : DEFAULT_EXPIRY_HOURS;
        Offer offer = offers.saveAndFlush(new Offer(matchId, orgId, currentUser.currentUserId(),
                request.amountCents(), blankToNull(request.conditions()),
                OffsetDateTime.now(ZoneOffset.UTC).plusHours(hours)));
        // created_at lo rellena la base de datos
        entityManager.refresh(offer);
        n.match().startNegotiation();
        publish(pending.isPresent() ? OfferEvent.Type.COUNTERED : OfferEvent.Type.MADE, n, offer, null);
        return offer;
    }

    @Transactional
    public Offer accept(UUID orgId, UUID matchId, UUID offerId) {
        Negotiation n = respond(orgId, matchId);
        Offer offer = counterpartOffer(orgId, matchId, offerId, "aceptar");
        // E9-1: sin cuenta de cobros activa no se puede pagar al transportista
        payoutAccounts.requireReadyToBeBooked(n.trip().getOrgId());
        offer.changeStatus(OfferStatus.ACCEPTED);
        n.match().accept();
        offers.flush();
        // E9: la reserva nace con la aceptación; si no cabe en el viaje, se deshace todo (422)
        var booking = bookings.confirm(new ConfirmBooking(matchId, offer.getId(), n.trip().getId(),
                n.shipment().getId(), n.trip().getOrgId(), n.shipment().getOrgId(), offer.getAmountCents()));
        publish(OfferEvent.Type.ACCEPTED, n, offer, booking.getId());
        return offer;
    }

    @Transactional
    public Offer reject(UUID orgId, UUID matchId, UUID offerId) {
        Negotiation n = respond(orgId, matchId);
        Offer offer = counterpartOffer(orgId, matchId, offerId, "rechazar");
        offer.changeStatus(OfferStatus.REJECTED);
        publish(OfferEvent.Type.REJECTED, n, offer, null);
        return offer;
    }

    @Transactional
    public Offer withdraw(UUID orgId, UUID matchId, UUID offerId) {
        offers.expirePending(matchId);
        negotiation(orgId, matchId, true);
        Offer offer = find(matchId, offerId);
        if (!offer.getMadeByOrg().equals(orgId)) {
            throw new BusinessRuleException("Solo puede retirar la oferta quien la hizo");
        }
        offer.changeStatus(OfferStatus.WITHDRAWN);
        return offer;
    }

    private void publish(OfferEvent.Type type, Negotiation n, Offer offer, UUID bookingId) {
        publisher.publishEvent(new OfferEvent(type, n.match().getId(), offer.getId(), offer.getMadeByOrg(),
                n.trip().getOrgId(), n.shipment().getOrgId(), n.trip().getId(), n.shipment().getId(),
                offer.getAmountCents(), n.shipment().getPickupAddress(), n.shipment().getDropoffAddress(),
                bookingId));
    }

    private Negotiation respond(UUID orgId, UUID matchId) {
        offers.expirePending(matchId);
        Negotiation n = negotiation(orgId, matchId, true);
        requireOpen(n);
        return n;
    }

    private Offer counterpartOffer(UUID orgId, UUID matchId, UUID offerId, String action) {
        Offer offer = find(matchId, offerId);
        if (offer.getMadeByOrg().equals(orgId)) {
            throw new BusinessRuleException("No puedes %s tu propia oferta".formatted(action));
        }
        return offer;
    }

    private Offer find(UUID matchId, UUID offerId) {
        return offers.findByIdAndMatchId(offerId, matchId).orElseThrow(() -> new NotFoundException("Oferta", offerId));
    }

    private Negotiation negotiation(UUID orgId, UUID matchId, boolean lock) {
        Optional<Match> match = lock ? matches.findByIdForUpdate(matchId) : matches.findById(matchId);
        Match m = match.orElseThrow(() -> new NotFoundException("Coincidencia", matchId));
        Trip trip = trips.findByIds(List.of(m.getTripId())).getFirst();
        Shipment shipment = shipments.findByIds(List.of(m.getShipmentId())).getFirst();
        Negotiation n = new Negotiation(m, trip, shipment);
        if (!n.involves(orgId)) {
            // Para terceros la coincidencia no existe (regla 4 de AGENTS.md)
            throw new NotFoundException("Coincidencia", matchId);
        }
        return n;
    }

    private static void requireOpen(Negotiation n) {
        if (n.match().isClosed()) {
            throw new BusinessRuleException("La coincidencia ya está cerrada (estado '%s')"
                    .formatted(n.match().getStatus().value()));
        }
        if (!n.trip().getStatus().isOpenForMatching()) {
            throw new BusinessRuleException("El viaje ya no admite mercancía");
        }
        ShipmentStatus s = n.shipment().getStatus();
        if (s != ShipmentStatus.OPEN && s != ShipmentStatus.MATCHED) {
            throw new BusinessRuleException("La mercancía ya no está disponible");
        }
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
