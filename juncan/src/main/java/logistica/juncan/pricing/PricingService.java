package logistica.juncan.pricing;

import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import logistica.juncan.fleet.Vehicle;
import logistica.juncan.fleet.VehicleService;
import logistica.juncan.matching.Match;
import logistica.juncan.matching.MatchingService;
import logistica.juncan.matching.MatchingService.MatchView;
import logistica.juncan.pricing.PriceFormula.Input;
import logistica.juncan.pricing.PriceFormula.Result;
import logistica.juncan.pricing.PricingDtos.PriceEstimateResponse;
import logistica.juncan.pricing.PricingDtos.PriceLine;
import logistica.juncan.shipments.Shipment;
import logistica.juncan.trips.Trip;
import org.locationtech.jts.geom.Point;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Precio recomendado de una coincidencia (E8-1). Lo ven las dos partes. Se calcula la primera vez
 * que se pide y se guarda en {@code price_estimates} con todas sus entradas; se reutiliza mientras
 * no cambien la versión ni los parámetros de la fórmula.
 */
@Service
@Transactional(readOnly = true)
public class PricingService {

    private static final double EARTH_RADIUS_KM = 6371.0088;

    private final MatchingService matching;
    private final VehicleService vehicles;
    private final PriceFormula formula;
    private final PriceEstimateRepository estimates;
    private final EntityManager entityManager;

    public PricingService(MatchingService matching, VehicleService vehicles, PriceFormula formula,
            PriceEstimateRepository estimates, EntityManager entityManager) {
        this.matching = matching;
        this.vehicles = vehicles;
        this.formula = formula;
        this.estimates = estimates;
        this.entityManager = entityManager;
    }

    @Transactional
    public PriceEstimateResponse estimate(UUID orgId, UUID matchId) {
        MatchView view = matching.get(orgId, matchId);
        String key = formula.key();
        PriceEstimate estimate = estimates
                .findFirstByMatchIdAndFormulaVersionOrderByCreatedAtDesc(matchId, PriceFormula.VERSION)
                .filter(e -> key.equals(e.getInputs().get("key")))
                .orElseGet(() -> calculate(view, key));
        return toResponse(estimate);
    }

    private PriceEstimate calculate(MatchView view, String key) {
        Match match = view.match();
        Trip trip = view.trip();
        Shipment shipment = view.shipment();
        Vehicle vehicle = vehicles.getOwned(trip.getOrgId(), trip.getVehicleId());
        Input input = new Input(distanceKm(shipment.getPickupLocation(), shipment.getDropoffLocation()),
                match.getDetourM() == null ? 0 : match.getDetourM() / 1000.0, shipment.getTotalPositions(),
                vehicle.getPalletPositions(), shipment.getTotalWeightKg(), vehicle.getPayloadKg(),
                trip.getPriceFloorCents());
        Result r = formula.apply(input);

        Map<String, Object> inputs = new LinkedHashMap<>();
        inputs.put("key", key);
        inputs.put("parameters", formula.parameters());
        inputs.put("data", Map.of("straightKm", input.straightKm(), "detourKm", input.detourKm(),
                "positions", input.positions(), "vehiclePositions", input.vehiclePositions(),
                "weightKg", input.weightKg(), "payloadKg", input.payloadKg(),
                "tripFloorCents", input.tripFloorCents() == null ? 0 : input.tripFloorCents()));
        inputs.put("carriedKm", r.carriedKm());
        inputs.put("subtotalCents", r.subtotalCents());
        inputs.put("marginCents", r.marginCents());
        inputs.put("floorCents", r.floorCents());
        inputs.put("floorApplied", r.floorApplied());
        inputs.put("lines", r.lines().stream()
                .map(l -> Map.of("concept", l.concept(), "detail", l.detail(), "cents", l.cents())).toList());

        PriceEstimate estimate = estimates.saveAndFlush(new PriceEstimate(match.getId(), PriceFormula.VERSION,
                r.extraKm(), r.extraMin(), r.handlingCents(), r.spaceShare(), r.weightShare(), r.recommendedCents(),
                inputs));
        // created_at lo rellena la base de datos
        entityManager.refresh(estimate);
        return estimate;
    }

    @SuppressWarnings("unchecked")
    private static PriceEstimateResponse toResponse(PriceEstimate e) {
        Map<String, Object> in = e.getInputs();
        List<PriceLine> lines = ((List<Map<String, Object>>) in.get("lines")).stream()
                .map(l -> new PriceLine((String) l.get("concept"), (String) l.get("detail"),
                        ((Number) l.get("cents")).intValue()))
                .toList();
        return new PriceEstimateResponse(e.getId(), e.getMatchId(), e.getFormulaVersion(), e.getRecommendedCents(),
                e.getExtraKm(), e.getExtraMin(), new BigDecimal(in.get("carriedKm").toString()), e.getSpaceShare(),
                e.getWeightShare(), e.getTollsCents(), e.getHandlingCents(), ((Number) in.get("floorCents")).intValue(),
                (Boolean) in.get("floorApplied"), true, lines, e.getCreatedAt());
    }

    /** Distancia en línea recta (haversine) en km. */
    static double distanceKm(Point a, Point b) {
        double lat1 = Math.toRadians(a.getY());
        double lat2 = Math.toRadians(b.getY());
        double dLat = lat2 - lat1;
        double dLon = Math.toRadians(b.getX() - a.getX());
        double h = Math.pow(Math.sin(dLat / 2), 2) + Math.cos(lat1) * Math.cos(lat2) * Math.pow(Math.sin(dLon / 2), 2);
        return 2 * EARTH_RADIUS_KM * Math.asin(Math.sqrt(h));
    }
}
