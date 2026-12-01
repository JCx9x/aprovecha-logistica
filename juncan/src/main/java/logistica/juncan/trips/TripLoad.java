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
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Carga a bordo entre una parada de recogida y otra de entrega: propia del transportista
 * ({@code own}) o de una reserva ({@code booking}, con {@code bookingId}).
 */
@Entity
@Table(name = "trip_loads")
public class TripLoad {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "trip_id", nullable = false)
    private Trip trip;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "load_source")
    private LoadSource source;

    @Column(name = "booking_id", unique = true)
    private UUID bookingId;

    @ManyToOne(optional = false)
    @JoinColumn(name = "pickup_stop_id", nullable = false)
    private TripStop pickupStop;

    @ManyToOne(optional = false)
    @JoinColumn(name = "dropoff_stop_id", nullable = false)
    private TripStop dropoffStop;

    @Column(name = "pallet_positions", nullable = false)
    private int palletPositions;

    @Column(name = "weight_kg", nullable = false)
    private int weightKg;

    @Column(name = "volume_m3", nullable = false, precision = 6, scale = 2)
    private BigDecimal volumeM3;

    protected TripLoad() {
    }

    private TripLoad(Trip trip, LoadSource source, UUID bookingId, TripStop pickupStop, TripStop dropoffStop,
            int palletPositions, int weightKg, BigDecimal volumeM3) {
        this.trip = trip;
        this.source = source;
        this.bookingId = bookingId;
        this.pickupStop = pickupStop;
        this.dropoffStop = dropoffStop;
        this.palletPositions = palletPositions;
        this.weightKg = weightKg;
        this.volumeM3 = volumeM3;
    }

    public static TripLoad own(Trip trip, TripStop pickupStop, TripStop dropoffStop, int palletPositions,
            int weightKg, BigDecimal volumeM3) {
        return new TripLoad(trip, LoadSource.OWN, null, pickupStop, dropoffStop, palletPositions, weightKg,
                volumeM3);
    }

    /** Carga de una reserva (E9): ocupa capacidad entre las paradas de recogida y entrega que se insertan. */
    public static TripLoad booking(Trip trip, UUID bookingId, TripStop pickupStop, TripStop dropoffStop,
            int palletPositions, int weightKg, BigDecimal volumeM3) {
        return new TripLoad(trip, LoadSource.BOOKING, bookingId, pickupStop, dropoffStop, palletPositions,
                weightKg, volumeM3);
    }

    public UUID getId() { return id; }
    public LoadSource getSource() { return source; }
    public UUID getBookingId() { return bookingId; }
    public TripStop getPickupStop() { return pickupStop; }
    public TripStop getDropoffStop() { return dropoffStop; }
    public int getPalletPositions() { return palletPositions; }
    public int getWeightKg() { return weightKg; }
    public BigDecimal getVolumeM3() { return volumeM3; }
}
