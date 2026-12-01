package logistica.juncan.matching;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import logistica.juncan.shared.GeoPoint;
import logistica.juncan.shipments.Shipment;
import logistica.juncan.trips.Trip;
import logistica.juncan.trips.TripStatus;
import logistica.juncan.trips.TripStop;

public final class MatchDtos {

    private MatchDtos() {
    }

    /**
     * Coincidencia con lo que cada parte necesita ver de la otra. Solo datos operativos: nada de
     * contacto hasta que haya reserva (E10-1).
     */
    public record MatchResponse(
            UUID id,
            MatchOrigin origin,
            MatchStatus status,
            int fromLegIdx,
            int toLegIdx,
            Integer detourM,
            BigDecimal score,
            OffsetDateTime createdAt,
            TripInfo trip,
            ShipmentInfo shipment) {

        public static MatchResponse from(MatchingService.MatchView v) {
            Match m = v.match();
            return new MatchResponse(m.getId(), m.getOrigin(), m.getStatus(), m.getFromLegIdx(), m.getToLegIdx(),
                    m.getDetourM(), m.getScore(), m.getCreatedAt(), TripInfo.from(v.trip()),
                    ShipmentInfo.from(v.shipment()));
        }
    }

    public record TripInfo(
            UUID id,
            UUID orgId,
            TripStatus status,
            OffsetDateTime departureAt,
            String originAddress,
            String destinationAddress) {

        static TripInfo from(Trip t) {
            List<TripStop> stops = t.getStops();
            return new TripInfo(t.getId(), t.getOrgId(), t.getStatus(), t.getDepartureAt(),
                    stops.isEmpty() ? null : stops.getFirst().getAddress(),
                    stops.isEmpty() ? null : stops.getLast().getAddress());
        }
    }

    public record ShipmentInfo(
            UUID id,
            UUID orgId,
            String pickupAddress,
            GeoPoint pickupLocation,
            OffsetDateTime pickupFrom,
            OffsetDateTime pickupTo,
            String dropoffAddress,
            GeoPoint dropoffLocation,
            OffsetDateTime dropoffFrom,
            OffsetDateTime dropoffTo,
            int totalPositions,
            int totalWeightKg,
            BigDecimal totalVolumeM3,
            Integer targetPriceCents) {

        static ShipmentInfo from(Shipment s) {
            return new ShipmentInfo(s.getId(), s.getOrgId(), s.getPickupAddress(),
                    GeoPoint.from(s.getPickupLocation()), s.getPickupFrom(), s.getPickupTo(), s.getDropoffAddress(),
                    GeoPoint.from(s.getDropoffLocation()), s.getDropoffFrom(), s.getDropoffTo(),
                    s.getTotalPositions(), s.getTotalWeightKg(), s.getTotalVolumeM3(), s.getTargetPriceCents());
        }
    }
}
