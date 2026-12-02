package logistica.juncan.bookings;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Ventana de seguimiento GPS de una reserva (E11-1): empieza con el consentimiento del conductor
 * al recoger y termina en la entrega o cuando él la detiene. Las posiciones van en
 * {@code location_pings} y se borran a partir de {@code purge_after} o antes si el operador acorta
 * el plazo ({@link TrackingService#purgeExpired}); la sesión se queda con {@code purged_at}.
 */
@Entity
@Table(name = "tracking_sessions")
public class TrackingSession {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "trip_id", nullable = false)
    private UUID tripId;

    @Column(name = "booking_id")
    private UUID bookingId;

    @Column(name = "driver_id", nullable = false)
    private UUID driverId;

    @Column(name = "consent_at", nullable = false)
    private OffsetDateTime consentAt;

    @Column(name = "started_at", nullable = false)
    private OffsetDateTime startedAt;

    @Column(name = "ended_at")
    private OffsetDateTime endedAt;

    @Column(name = "purge_after", nullable = false)
    private OffsetDateTime purgeAfter;

    /** Cuándo se borraron sus posiciones; solo lo escribe la purga. */
    @Column(name = "purged_at", insertable = false, updatable = false)
    private OffsetDateTime purgedAt;

    protected TrackingSession() {
    }

    TrackingSession(UUID tripId, UUID bookingId, UUID driverId, OffsetDateTime now, Duration retention) {
        this.tripId = tripId;
        this.bookingId = bookingId;
        this.driverId = driverId;
        this.consentAt = now;
        this.startedAt = now;
        this.purgeAfter = now.plus(retention);
    }

    /** Cierra la sesión; el plazo de retención empieza a contar desde el final. */
    void end(OffsetDateTime now, Duration retention) {
        if (endedAt == null) {
            endedAt = now;
            purgeAfter = now.plus(retention);
        }
    }

    public boolean isActive() { return endedAt == null; }
    public UUID getId() { return id; }
    public UUID getTripId() { return tripId; }
    public UUID getBookingId() { return bookingId; }
    public UUID getDriverId() { return driverId; }
    public OffsetDateTime getConsentAt() { return consentAt; }
    public OffsetDateTime getStartedAt() { return startedAt; }
    public OffsetDateTime getEndedAt() { return endedAt; }
    public OffsetDateTime getPurgeAfter() { return purgeAfter; }
    public OffsetDateTime getPurgedAt() { return purgedAt; }
}
