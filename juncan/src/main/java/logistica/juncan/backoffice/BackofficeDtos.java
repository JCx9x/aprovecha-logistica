package logistica.juncan.backoffice;

import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import logistica.juncan.shared.GeoPoint;
import logistica.juncan.shipments.ShipmentStatus;
import logistica.juncan.trips.TripStatus;

public final class BackofficeDtos {

    private BackofficeDtos() {
    }

    /** Parada del viaje para el mapa del backoffice. */
    public record OperatorStop(String address, GeoPoint location) {
    }

    /**
     * Viaje abierto de cualquier empresa (E5-1). {@code freePositions}: posiciones libres de cada
     * tramo, en orden; {@code minFreePositions}: el hueco que se puede garantizar en todo el viaje.
     */
    public record OperatorTripResponse(
            UUID id,
            UUID orgId,
            String orgName,
            TripStatus status,
            OffsetDateTime departureAt,
            String originAddress,
            String destinationAddress,
            List<OperatorStop> stops,
            List<Integer> freePositions,
            int minFreePositions,
            int maxDetourKm,
            Integer priceFloorCents) {
    }

    /** Mercancía publicada sin reservar de cualquier empresa (E5-1). */
    public record OperatorShipmentResponse(
            UUID id,
            UUID orgId,
            String orgName,
            ShipmentStatus status,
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
            Integer targetPriceCents,
            OffsetDateTime createdAt) {
    }

    /** Coincidencia manual: el operador propone este viaje para esta mercancía (E5-2). */
    public record ManualMatchRequest(@NotNull UUID tripId, @NotNull UUID shipmentId) {
    }

    /**
     * Métricas del piloto (E12-1) entre {@code from} y {@code to} (fechas de alta, ambas incluidas)
     * y, con {@code corridor}, solo lo que pasa por esa dirección. {@code closeRate}: reservas no
     * canceladas / coincidencias. {@code avgHoursToMatch}: horas medias desde el alta de la
     * mercancía hasta su reserva.
     */
    public record PilotMetricsResponse(
            LocalDate from,
            LocalDate to,
            String corridor,
            long tripsPublished,
            long shipmentsPublished,
            long matches,
            long manualMatches,
            long bookings,
            long cancelledBookings,
            long deliveredBookings,
            BigDecimal closeRate,
            Integer avgPriceCents,
            Integer avgPricePerPalletCents,
            BigDecimal avgHoursToMatch,
            long openIncidents) {
    }
}
