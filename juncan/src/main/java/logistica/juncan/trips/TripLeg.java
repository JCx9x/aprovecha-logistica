package logistica.juncan.trips;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.locationtech.jts.geom.LineString;

/**
 * Tramo entre dos paradas consecutivas con su capacidad libre. Es una tabla derivada: solo la
 * escribe {@link TripCapacityService}; la fuente de verdad son paradas y cargas.
 */
@Entity
@Table(name = "trip_legs")
@IdClass(TripLeg.Key.class)
public class TripLeg {

    @Id
    @Column(name = "trip_id")
    private UUID tripId;

    @Id
    @Column(name = "idx")
    private int idx;

    @Column(name = "from_stop_id", nullable = false)
    private UUID fromStopId;

    @Column(name = "to_stop_id", nullable = false)
    private UUID toStopId;

    @JdbcTypeCode(SqlTypes.GEOGRAPHY)
    @Column(columnDefinition = "geography(LineString,4326)")
    private LineString geom;

    @Column(name = "free_positions", nullable = false)
    private int freePositions;

    @Column(name = "free_weight_kg", nullable = false)
    private int freeWeightKg;

    @Column(name = "free_volume_m3", nullable = false, precision = 6, scale = 2)
    private BigDecimal freeVolumeM3;

    protected TripLeg() {
    }

    TripLeg(UUID tripId, int idx, UUID fromStopId, UUID toStopId, LineString geom, int freePositions,
            int freeWeightKg, BigDecimal freeVolumeM3) {
        this.tripId = tripId;
        this.idx = idx;
        this.fromStopId = fromStopId;
        this.toStopId = toStopId;
        this.geom = geom;
        this.freePositions = freePositions;
        this.freeWeightKg = freeWeightKg;
        this.freeVolumeM3 = freeVolumeM3;
    }

    public UUID getTripId() { return tripId; }
    public int getIdx() { return idx; }
    public UUID getFromStopId() { return fromStopId; }
    public UUID getToStopId() { return toStopId; }
    public LineString getGeom() { return geom; }
    public int getFreePositions() { return freePositions; }
    public int getFreeWeightKg() { return freeWeightKg; }
    public BigDecimal getFreeVolumeM3() { return freeVolumeM3; }

    /** Clave compuesta (trip_id, idx). */
    public static class Key implements Serializable {
        private UUID tripId;
        private int idx;

        public Key() {
        }

        public Key(UUID tripId, int idx) {
            this.tripId = tripId;
            this.idx = idx;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Key k && idx == k.idx && Objects.equals(tripId, k.tripId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(tripId, idx);
        }
    }
}
