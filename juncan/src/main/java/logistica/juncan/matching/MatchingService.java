package logistica.juncan.matching;

import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import logistica.juncan.matching.MatchRepository.Candidate;
import logistica.juncan.organizations.OrganizationService;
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
 * Matching automático (E7-1, primera versión): prefiltro PostGIS + capacidad por tramo en
 * {@link MatchRepository#findCandidates}, puntuación por desvío y alta de las coincidencias.
 *
 * <p>Pendiente: desvío real con Amazon Location sobre los mejores candidatos y avisos (E7-3).
 */
@Service
@Transactional(readOnly = true)
public class MatchingService {

    private final ApplicationEventPublisher publisher;

    public static final int DEFAULT_RADIUS_KM = 30;
    /** Radio con el que el operador puede casar a mano: más amplio que el automático. */
    public static final int MANUAL_RADIUS_KM = 100;

    /** Coincidencia con el viaje y la mercancía, para mapear a la respuesta. */
    public record MatchView(Match match, Trip trip, Shipment shipment) {
    }

    private final MatchRepository matches;
    private final ShipmentService shipments;
    private final TripService trips;
    private final EntityManager entityManager;
    private final OrganizationService organizations;

    public MatchingService(MatchRepository matches, ShipmentService shipments, TripService trips,
            EntityManager entityManager, OrganizationService organizations, ApplicationEventPublisher publisher) {
        this.publisher = publisher;
        this.organizations = organizations;
        this.matches = matches;
        this.shipments = shipments;
        this.trips = trips;
        this.entityManager = entityManager;
    }

    /**
     * Busca viajes compatibles con la mercancía y guarda las coincidencias nuevas como
     * {@code auto}/{@code suggested}. Las ya existentes no se tocan (pueden estar en negociación).
     */
    @Transactional
    public List<MatchView> search(UUID orgId, UUID shipmentId, int radiusKm) {
        Shipment shipment = shipments.get(orgId, shipmentId);
        if (shipment.getStatus() != ShipmentStatus.OPEN && shipment.getStatus() != ShipmentStatus.MATCHED) {
            throw new BusinessRuleException("Solo se buscan viajes para mercancía publicada");
        }
        for (Candidate c : matches.findCandidates(shipmentId, radiusKm * 1000)) {
            if (matches.findByTripIdAndShipmentId(c.getTripId(), shipmentId).isEmpty()) {
                Match match = matches.saveAndFlush(Match.auto(c.getTripId(), shipmentId, c.getFromLegIdx(),
                        c.getToLegIdx(), c.getDetourM(), score(c)));
                // created_at lo rellena la base de datos
                entityManager.refresh(match);
            }
        }
        List<Match> found = matches.findByShipment(shipmentId);
        if (!found.isEmpty()) {
            shipments.markMatched(shipmentId);
        }
        return views(found);
    }

    /**
     * Coincidencia manual del operador (E5-2): propone a las dos partes un viaje para una
     * mercancía. El viaje tiene que pasar el mismo filtro que el matching automático (cerca de
     * recogida y entrega, en orden, en fecha y con hueco en los tramos) con un radio de
     * {@value #MANUAL_RADIUS_KM} km; si no, {@code 422}. La comprobación de operador la hace quien
     * llama. Las dos partes reciben un aviso ({@link ManualMatchCreated}, E10-2).
     */
    @Transactional
    public MatchView createManual(UUID tripId, UUID shipmentId, UUID operatorId) {
        Shipment shipment = shipments.findByIds(List.of(shipmentId)).stream().findFirst()
                .orElseThrow(() -> new NotFoundException("Mercancía", shipmentId));
        Trip trip = trips.findByIds(List.of(tripId)).stream().findFirst()
                .orElseThrow(() -> new NotFoundException("Viaje", tripId));
        if (shipment.getStatus() != ShipmentStatus.OPEN && shipment.getStatus() != ShipmentStatus.MATCHED) {
            throw new BusinessRuleException("La mercancía no está publicada o ya está reservada");
        }
        if (!trip.getStatus().isOpenForMatching()) {
            throw new BusinessRuleException("El viaje no está publicado");
        }
        if (matches.findByTripIdAndShipmentId(tripId, shipmentId).isPresent()) {
            throw new BusinessRuleException("Ya existe una coincidencia entre ese viaje y esa mercancía");
        }
        Candidate c = matches.findCandidates(shipmentId, MANUAL_RADIUS_KM * 1000).stream()
                .filter(x -> x.getTripId().equals(tripId)).findFirst()
                .orElseThrow(() -> new BusinessRuleException(
                        "El viaje no pasa cerca de la recogida y la entrega, no va en fecha o no tiene hueco"));
        Match match = matches.saveAndFlush(Match.manual(tripId, shipmentId, c.getFromLegIdx(), c.getToLegIdx(),
                c.getDetourM(), score(c), operatorId));
        entityManager.refresh(match);
        shipments.markMatched(shipmentId);
        publisher.publishEvent(new ManualMatchCreated(match.getId(), tripId, shipmentId, trip.getOrgId(),
                shipment.getOrgId(), shipment.getPickupAddress(), shipment.getDropoffAddress()));
        return views(List.of(match)).getFirst();
    }

    /** Coincidencias de una mercancía del cargador (lado cargador). */
    public List<MatchView> findByShipment(UUID orgId, UUID shipmentId) {
        shipments.get(orgId, shipmentId);
        return views(matches.findByShipment(shipmentId));
    }

    /** Coincidencias de un viaje del transportista (lado transportista, E7-2). */
    public List<MatchView> findByTrip(UUID orgId, UUID tripId) {
        trips.get(orgId, tripId);
        return views(matches.findByTrip(tripId));
    }

    /** Coincidencias de todos los viajes y mercancías de la empresa, de la más reciente a la más antigua. */
    public List<MatchView> findByOrganization(UUID orgId, MatchStatus status) {
        organizations.get(orgId);
        return views(matches.findByParty(orgId, status == null ? null : status.value()));
    }

    /** Detalle de una coincidencia; para quien no es parte, no existe. */
    public MatchView get(UUID orgId, UUID matchId) {
        Match match = matches.findById(matchId).orElseThrow(() -> new NotFoundException("Coincidencia", matchId));
        MatchView view = views(List.of(match)).getFirst();
        if (!view.trip().getOrgId().equals(orgId) && !view.shipment().getOrgId().equals(orgId)) {
            throw new NotFoundException("Coincidencia", matchId);
        }
        return view;
    }

    /** Coincidencia por id sin comprobar permisos: solo para procesos internos (chat por WebSocket). */
    public java.util.Optional<MatchView> findInternal(UUID matchId) {
        return matches.findById(matchId).map(m -> views(List.of(m)).getFirst());
    }

    /** 100 sin desvío, 0 en el desvío máximo que acepta el transportista. */
    static BigDecimal score(Candidate c) {
        double max = c.getMaxDetourKm() * 1000.0;
        double value = max <= 0 ? 0 : Math.max(0, 100 * (1 - c.getDetourM() / max));
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
    }

    private List<MatchView> views(List<Match> list) {
        Map<UUID, Trip> tripById = trips.findByIds(list.stream().map(Match::getTripId).distinct().toList())
                .stream().collect(Collectors.toMap(Trip::getId, Function.identity()));
        Map<UUID, Shipment> shipmentById = shipments.findByIds(
                        list.stream().map(Match::getShipmentId).distinct().toList())
                .stream().collect(Collectors.toMap(Shipment::getId, Function.identity()));
        return list.stream()
                .map(m -> new MatchView(m, tripById.get(m.getTripId()), shipmentById.get(m.getShipmentId())))
                .toList();
    }
}
