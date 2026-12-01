package logistica.juncan.backoffice;

import java.text.Normalizer;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import logistica.juncan.backoffice.BackofficeDtos.OperatorShipmentResponse;
import logistica.juncan.backoffice.BackofficeDtos.OperatorStop;
import logistica.juncan.backoffice.BackofficeDtos.OperatorTripResponse;
import logistica.juncan.backoffice.BackofficeDtos.PilotMetricsResponse;
import logistica.juncan.matching.MatchDtos.MatchResponse;
import logistica.juncan.matching.MatchingService;
import logistica.juncan.organizations.CurrentUserService;
import logistica.juncan.organizations.OrganizationService;
import logistica.juncan.shared.BusinessRuleException;
import logistica.juncan.shared.ForbiddenException;
import logistica.juncan.shared.GeoPoint;
import logistica.juncan.shipments.Shipment;
import logistica.juncan.shipments.ShipmentService;
import logistica.juncan.trips.Trip;
import logistica.juncan.trips.TripLeg;
import logistica.juncan.trips.TripService;
import logistica.juncan.trips.TripService.TripDetails;
import logistica.juncan.trips.TripStop;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Backoffice del operador: viajes y mercancías abiertos de todas las empresas (E5-1),
 * coincidencias manuales (E5-2) y métricas del piloto (E12-1). Todo exige ser operador.
 *
 * <p>Filtros: {@code corridor} busca el texto en las direcciones (sin mayúsculas ni tildes) y
 * {@code from}/{@code to} acotan la fecha de salida del viaje o el inicio de la recogida.
 */
@Service
@Transactional(readOnly = true)
public class BackofficeService {

    /** Sin fechas, las métricas cubren los últimos 90 días. */
    static final int DEFAULT_METRICS_DAYS = 90;

    private final TripService trips;
    private final ShipmentService shipments;
    private final MatchingService matching;
    private final OrganizationService organizations;
    private final CurrentUserService currentUser;
    private final PilotMetricsQueries metrics;

    public BackofficeService(TripService trips, ShipmentService shipments, MatchingService matching,
            OrganizationService organizations, CurrentUserService currentUser, PilotMetricsQueries metrics) {
        this.trips = trips;
        this.shipments = shipments;
        this.matching = matching;
        this.organizations = organizations;
        this.currentUser = currentUser;
        this.metrics = metrics;
    }

    public List<OperatorTripResponse> trips(String corridor, LocalDate from, LocalDate to) {
        requireOperator();
        Map<UUID, String> names = new HashMap<>();
        return trips.findOpenForOperator().stream()
                .filter(d -> inRange(d.trip().getDepartureAt(), from, to))
                .filter(d -> matches(corridor, d.trip().getStops().stream().map(TripStop::getAddress)))
                .map(d -> toTrip(d, names))
                .toList();
    }

    public List<OperatorShipmentResponse> shipments(String corridor, LocalDate from, LocalDate to) {
        requireOperator();
        Map<UUID, String> names = new HashMap<>();
        return shipments.findOpenForOperator().stream()
                .filter(s -> inRange(s.getPickupFrom(), from, to))
                .filter(s -> matches(corridor, Stream.of(s.getPickupAddress(), s.getDropoffAddress())))
                .map(s -> toShipment(s, names))
                .toList();
    }

    @Transactional
    public MatchResponse createManualMatch(UUID tripId, UUID shipmentId) {
        requireOperator();
        return MatchResponse.from(matching.createManual(tripId, shipmentId, currentUser.currentUserId()));
    }

    public PilotMetricsResponse metrics(String corridor, LocalDate from, LocalDate to) {
        requireOperator();
        LocalDate end = to != null ? to : LocalDate.now(ZoneOffset.UTC);
        LocalDate start = from != null ? from : end.minusDays(DEFAULT_METRICS_DAYS);
        if (start.isAfter(end)) {
            throw new BusinessRuleException("La fecha de inicio tiene que ser anterior a la de fin");
        }
        return metrics.metrics(start, end, blankToNull(corridor));
    }

    private void requireOperator() {
        if (!organizations.isOperator()) {
            throw new ForbiddenException("Solo el operador accede al backoffice");
        }
    }

    private OperatorTripResponse toTrip(TripDetails d, Map<UUID, String> names) {
        Trip t = d.trip();
        List<TripStop> stops = t.getStops();
        List<Integer> free = d.legs().stream().map(TripLeg::getFreePositions).toList();
        return new OperatorTripResponse(t.getId(), t.getOrgId(), name(t.getOrgId(), names), t.getStatus(),
                t.getDepartureAt(), stops.isEmpty() ? null : stops.getFirst().getAddress(),
                stops.isEmpty() ? null : stops.getLast().getAddress(),
                stops.stream().map(s -> new OperatorStop(s.getAddress(), GeoPoint.from(s.getLocation()))).toList(),
                free, free.stream().mapToInt(Integer::intValue).min().orElse(0), t.getMaxDetourKm(),
                t.getPriceFloorCents());
    }

    private OperatorShipmentResponse toShipment(Shipment s, Map<UUID, String> names) {
        return new OperatorShipmentResponse(s.getId(), s.getOrgId(), name(s.getOrgId(), names), s.getStatus(),
                s.getPickupAddress(), GeoPoint.from(s.getPickupLocation()), s.getPickupFrom(), s.getPickupTo(),
                s.getDropoffAddress(), GeoPoint.from(s.getDropoffLocation()), s.getDropoffFrom(), s.getDropoffTo(),
                s.getTotalPositions(), s.getTotalWeightKg(), s.getTotalVolumeM3(), s.getTargetPriceCents(),
                s.getCreatedAt());
    }

    private String name(UUID orgId, Map<UUID, String> cache) {
        return cache.computeIfAbsent(orgId, id -> organizations.get(id).getLegalName());
    }

    private static boolean inRange(OffsetDateTime at, LocalDate from, LocalDate to) {
        if (at == null) return from == null && to == null;
        LocalDate day = at.withOffsetSameInstant(ZoneOffset.UTC).toLocalDate();
        return (from == null || !day.isBefore(from)) && (to == null || !day.isAfter(to));
    }

    private static boolean matches(String corridor, Stream<String> addresses) {
        String q = blankToNull(corridor);
        if (q == null) return true;
        String needle = fold(q);
        return addresses.anyMatch(a -> a != null && fold(a).contains(needle));
    }

    /** Minúsculas y sin tildes, para que «cadiz» encuentre «Cádiz». */
    static String fold(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}
