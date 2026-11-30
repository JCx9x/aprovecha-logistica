package logistica.juncan.bookings;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import logistica.juncan.shared.GeoPoint;
import logistica.juncan.trips.StopKind;
import logistica.juncan.trips.TripStatus;

public final class BookingDtos {

    private BookingDtos() {
    }

    /** Una de las dos partes de la reserva. Tras reservar, cada parte ve el nombre de la otra. */
    public record PartyResponse(UUID orgId, String legalName) {
    }

    /** Viaje de la reserva, con el vehículo y el conductor (visibles para las dos partes). */
    public record BookingTripResponse(
            UUID id,
            TripStatus status,
            OffsetDateTime departureAt,
            String vehiclePlate,
            String driverName) {
    }

    /** Mercancía reservada. */
    public record BookingShipmentResponse(
            UUID id,
            int totalPositions,
            int totalWeightKg,
            BigDecimal totalVolumeM3,
            String notes) {
    }

    /** Parada de recogida o entrega que la reserva insertó en el viaje, con su llegada y salida. */
    public record BookingStopResponse(
            UUID stopId,
            StopKind kind,
            GeoPoint location,
            String address,
            OffsetDateTime windowStart,
            OffsetDateTime windowEnd,
            OffsetDateTime arrivedAt,
            OffsetDateTime departedAt) {
    }

    public record BookingEventResponse(
            BookingStatus fromStatus,
            BookingStatus toStatus,
            String note,
            OffsetDateTime createdAt) {
    }

    /** {@code myRole}: papel de la empresa de la ruta en la reserva ({@code carrier} o {@code shipper}). */
    public record BookingResponse(
            UUID id,
            UUID matchId,
            UUID offerId,
            BookingStatus status,
            String myRole,
            int priceCents,
            int platformFeeCents,
            String termsVersion,
            OffsetDateTime confirmedAt,
            PartyResponse carrier,
            PartyResponse shipper,
            BookingTripResponse trip,
            BookingShipmentResponse shipment,
            BookingStopResponse pickup,
            BookingStopResponse dropoff,
            List<BookingEventResponse> events) {
    }
}
