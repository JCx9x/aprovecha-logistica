package logistica.juncan.bookings;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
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
            List<BookingEventResponse> events,
            List<ProofResponse> proofs,
            CancellationResponse cancellation,
            List<IncidentResponse> incidents) {
    }

    /**
     * Cancelación de la reserva (E9-4). Si está cancelada: quién ({@code cancelledBy}: {@code carrier}
     * o {@code shipper}), cuándo, el motivo y la penalización. Si no: si la empresa que consulta puede
     * cancelarla ahora ({@code canCancel}), la penalización que se aplicaría ({@code feeCents}) y
     * hasta cuándo es gratis para el cargador ({@code freeUntil}).
     */
    public record CancellationResponse(
            boolean canCancel,
            int feeCents,
            OffsetDateTime freeUntil,
            OffsetDateTime cancelledAt,
            String cancelledBy,
            String reason) {
    }

    /** Petición de cancelación; el motivo es opcional y queda en el historial. */
    public record CancelBookingRequest(@Size(max = 500) String reason) {
    }

    /** Incidencia abierta por una de las partes (E11-4). */
    public record OpenIncidentRequest(
            @NotNull IncidentKind kind,
            @NotBlank @Size(max = 2000) String description) {
    }

    /**
     * Incidencia de una reserva. {@code openedBy}: papel de quien la abrió ({@code carrier} o
     * {@code shipper}). {@code outcome} y {@code resolution} se rellenan al resolverla.
     */
    public record IncidentResponse(
            UUID id,
            IncidentKind kind,
            String description,
            String openedBy,
            boolean blocksPayout,
            OffsetDateTime createdAt,
            OffsetDateTime resolvedAt,
            IncidentOutcome outcome,
            String resolution) {
    }

    /** Incidencia vista por el operador, con los datos de la reserva para decidir. */
    public record OperatorIncidentResponse(
            IncidentResponse incident,
            UUID bookingId,
            BookingStatus bookingStatus,
            int priceCents,
            PartyResponse carrier,
            PartyResponse shipper,
            String route) {
    }

    /** Resolución del operador: qué pasa con el pago y por qué. */
    public record ResolveIncidentRequest(
            @NotNull IncidentOutcome outcome,
            @NotBlank @Size(max = 2000) String resolution) {
    }

    /**
     * Prueba de recogida o entrega (E11-3). Las fotos y la firma se descargan aparte:
     * {@code …/proofs/{id}/photos/{n}} (n desde 0) y {@code …/proofs/{id}/signature}.
     * {@code recordedAt} es cuándo la registró el conductor y {@code createdAt}, cuándo llegó al
     * servidor: difieren si se registró sin conexión.
     */
    public record ProofResponse(
            UUID id,
            ProofStage stage,
            String receiverName,
            String remarks,
            int photoCount,
            boolean hasSignature,
            GeoPoint location,
            OffsetDateTime recordedAt,
            OffsetDateTime createdAt) {
    }

    /** Consentimiento expreso del conductor para compartir su ubicación hasta la entrega (E11-1). */
    public record StartTrackingRequest(@NotNull Boolean consent) {
    }

    /** Última posición conocida del camión. */
    public record PositionResponse(GeoPoint location, OffsetDateTime recordedAt, BigDecimal speedKmh,
            BigDecimal accuracyM) {
    }

    /**
     * Seguimiento de una reserva: {@code state} es {@code none} (nunca se activó), {@code active} o
     * {@code ended}. La posición solo se ve mientras la sesión está activa (E11-2).
     */
    public record TrackingResponse(
            String state,
            OffsetDateTime startedAt,
            OffsetDateTime endedAt,
            PositionResponse lastPosition) {
    }

    /** Sesión de seguimiento activa del conductor, para que la app sepa si tiene que enviar posiciones. */
    public record DriverSessionResponse(UUID id, UUID bookingId, UUID tripId, OffsetDateTime startedAt) {
    }

    /** Posición GPS tal y como la manda la app: hora UTC, km/h y metros. */
    public record PingRequest(
            @NotNull Instant recordedAt,
            @NotNull @Valid GeoPoint location,
            @DecimalMin("0") @DecimalMax("9999.9") BigDecimal speedKmh,
            @DecimalMin("0") @DecimalMax("99999.9") BigDecimal accuracyM) {
    }

    /** Lote de posiciones (la app las acumula si no hay cobertura y las manda después). */
    public record PingsRequest(@NotEmpty @Size(max = 500) List<@Valid @NotNull PingRequest> pings) {
    }

    /** {@code accepted}: posiciones guardadas (una por sesión activa); se ignoran las repetidas o fuera de la sesión. */
    public record PingsResult(int sessions, int accepted) {
    }
}
