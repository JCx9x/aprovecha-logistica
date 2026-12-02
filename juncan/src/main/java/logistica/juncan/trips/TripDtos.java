package logistica.juncan.trips;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import logistica.juncan.shared.GeoPoint;

public final class TripDtos {

    private TripDtos() {
    }

    /**
     * Alta de un viaje. La primera parada es el origen, la última el destino y las intermedias
     * son paradas propias. Las cargas propias referencian paradas por su posición en
     * {@code stops} (0 = origen).
     */
    public record CreateTripRequest(
            @NotNull UUID vehicleId,
            @NotNull OffsetDateTime departureAt,
            @PositiveOrZero Integer departureFlexMin,
            @Positive Integer maxDetourKm,
            @Positive Integer maxDetourMin,
            @Positive Integer priceFloorCents,
            UUID driverId,
            @NotNull @Size(min = 2, max = 25) List<@NotNull @Valid StopRequest> stops,
            List<@NotNull @Valid OwnLoadRequest> ownLoads) {
    }

    /** Asignar conductor (miembro de la empresa) o quitarlo con {@code null}. */
    public record AssignDriverRequest(UUID driverId) {
    }

    public record StopRequest(
            @NotNull @Valid GeoPoint location,
            @NotBlank String address,
            OffsetDateTime windowStart,
            OffsetDateTime windowEnd) {
    }

    public record OwnLoadRequest(
            @NotNull @PositiveOrZero Integer pickupStopIndex,
            @NotNull @Positive Integer dropoffStopIndex,
            @NotNull @PositiveOrZero Integer palletPositions,
            @NotNull @PositiveOrZero Integer weightKg,
            @NotNull @DecimalMin("0") @Digits(integer = 4, fraction = 2) BigDecimal volumeM3) {
    }

    public record TripSummaryResponse(
            UUID id,
            TripStatus status,
            UUID vehicleId,
            UUID driverId,
            OffsetDateTime departureAt,
            String originAddress,
            String destinationAddress,
            int stopCount,
            Integer routeLengthM) {

        static TripSummaryResponse from(Trip t) {
            List<TripStop> stops = t.getStops();
            return new TripSummaryResponse(t.getId(), t.getStatus(), t.getVehicleId(), t.getDriverId(),
                    t.getDepartureAt(),
                    stops.isEmpty() ? null : stops.getFirst().getAddress(),
                    stops.isEmpty() ? null : stops.getLast().getAddress(), stops.size(), t.getRouteLengthM());
        }
    }

    public record TripResponse(
            UUID id,
            UUID orgId,
            UUID vehicleId,
            UUID driverId,
            TripStatus status,
            OffsetDateTime departureAt,
            int departureFlexMin,
            int maxDetourKm,
            int maxDetourMin,
            Integer priceFloorCents,
            Integer routeLengthM,
            OffsetDateTime createdAt,
            List<StopResponse> stops,
            List<LoadResponse> loads,
            List<LegResponse> legs) {

        static TripResponse from(TripService.TripDetails details) {
            Trip t = details.trip();
            return new TripResponse(t.getId(), t.getOrgId(), t.getVehicleId(), t.getDriverId(), t.getStatus(),
                    t.getDepartureAt(), t.getDepartureFlexMin(), t.getMaxDetourKm(), t.getMaxDetourMin(),
                    t.getPriceFloorCents(), t.getRouteLengthM(), t.getCreatedAt(),
                    t.getStops().stream().map(StopResponse::from).toList(),
                    t.getLoads().stream().map(LoadResponse::from).toList(),
                    details.legs().stream().map(LegResponse::from).toList());
        }
    }

    public record StopResponse(
            UUID id,
            BigDecimal seq,
            StopKind kind,
            GeoPoint location,
            String address,
            OffsetDateTime windowStart,
            OffsetDateTime windowEnd,
            OffsetDateTime arrivedAt,
            OffsetDateTime departedAt) {

        static StopResponse from(TripStop s) {
            return new StopResponse(s.getId(), s.getSeq(), s.getKind(), GeoPoint.from(s.getLocation()),
                    s.getAddress(), s.getWindowStart(), s.getWindowEnd(), s.getArrivedAt(), s.getDepartedAt());
        }
    }

    public record LoadResponse(
            UUID id,
            LoadSource source,
            UUID bookingId,
            UUID pickupStopId,
            UUID dropoffStopId,
            int palletPositions,
            int weightKg,
            BigDecimal volumeM3) {

        static LoadResponse from(TripLoad l) {
            return new LoadResponse(l.getId(), l.getSource(), l.getBookingId(), l.getPickupStop().getId(),
                    l.getDropoffStop().getId(), l.getPalletPositions(), l.getWeightKg(), l.getVolumeM3());
        }
    }

    /** Capacidad libre de un tramo (verde en la interfaz). */
    public record LegResponse(
            int idx,
            UUID fromStopId,
            UUID toStopId,
            int freePositions,
            int freeWeightKg,
            BigDecimal freeVolumeM3) {

        static LegResponse from(TripLeg l) {
            return new LegResponse(l.getIdx(), l.getFromStopId(), l.getToStopId(), l.getFreePositions(),
                    l.getFreeWeightKg(), l.getFreeVolumeM3());
        }
    }
}
