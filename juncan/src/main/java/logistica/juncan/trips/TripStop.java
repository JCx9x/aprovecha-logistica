package logistica.juncan.trips;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;
import logistica.juncan.shared.BusinessRuleException;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.locationtech.jts.geom.Point;

/**
 * Parada de un viaje. {@code seq} es numérico para poder insertar una parada entre dos
 * existentes (1.5 entre 1 y 2) sin renumerar.
 */
@Entity
@Table(name = "trip_stops")
public class TripStop {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "trip_id", nullable = false)
    private Trip trip;

    @Column(nullable = false)
    private BigDecimal seq;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "stop_kind")
    private StopKind kind;

    @JdbcTypeCode(SqlTypes.GEOGRAPHY)
    @Column(nullable = false, columnDefinition = "geography(Point,4326)")
    private Point location;

    @Column(nullable = false)
    private String address;

    @Column(name = "window_start")
    private OffsetDateTime windowStart;

    @Column(name = "window_end")
    private OffsetDateTime windowEnd;

    @Column(name = "arrived_at")
    private OffsetDateTime arrivedAt;

    @Column(name = "departed_at")
    private OffsetDateTime departedAt;

    protected TripStop() {
    }

    public TripStop(Trip trip, BigDecimal seq, StopKind kind, Point location, String address,
            OffsetDateTime windowStart, OffsetDateTime windowEnd) {
        this.trip = trip;
        this.seq = seq;
        this.kind = kind;
        this.location = location;
        this.address = address;
        this.windowStart = windowStart;
        this.windowEnd = windowEnd;
    }

    /** El conductor marca la llegada a la parada. */
    public void arrive(OffsetDateTime at) {
        if (arrivedAt != null) {
            throw new BusinessRuleException("Ya se marcó la llegada a %s".formatted(address));
        }
        arrivedAt = at;
    }

    /** El conductor marca la salida de la parada; exige haber marcado la llegada. */
    public void depart(OffsetDateTime at) {
        if (arrivedAt == null) {
            throw new BusinessRuleException("Marca primero la llegada a %s".formatted(address));
        }
        if (departedAt != null) {
            throw new BusinessRuleException("Ya se marcó la salida de %s".formatted(address));
        }
        departedAt = at;
    }

    public UUID getId() { return id; }
    public Trip getTrip() { return trip; }
    public BigDecimal getSeq() { return seq; }
    public StopKind getKind() { return kind; }
    public Point getLocation() { return location; }
    public String getAddress() { return address; }
    public OffsetDateTime getWindowStart() { return windowStart; }
    public OffsetDateTime getWindowEnd() { return windowEnd; }
    public OffsetDateTime getArrivedAt() { return arrivedAt; }
    public OffsetDateTime getDepartedAt() { return departedAt; }
}
