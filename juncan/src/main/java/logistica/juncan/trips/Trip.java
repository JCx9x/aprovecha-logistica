package logistica.juncan.trips;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import logistica.juncan.shared.BusinessRuleException;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.locationtech.jts.geom.LineString;

/**
 * Viaje de un transportista con sus paradas ordenadas y las cargas que lleva entre ellas. La
 * capacidad libre por tramo ({@link TripLeg}) se deriva de ambas en {@link TripCapacityService}.
 */
@Entity
@Table(name = "trips")
public class Trip {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "org_id", nullable = false)
    private UUID orgId;

    @Column(name = "vehicle_id", nullable = false)
    private UUID vehicleId;

    @Column(name = "driver_id")
    private UUID driverId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "trip_status")
    private TripStatus status = TripStatus.DRAFT;

    @Column(name = "departure_at", nullable = false)
    private OffsetDateTime departureAt;

    @Column(name = "departure_flex_min", nullable = false)
    private int departureFlexMin;

    @Column(name = "max_detour_km", nullable = false)
    private int maxDetourKm = 30;

    @Column(name = "max_detour_min", nullable = false)
    private int maxDetourMin = 45;

    /** Ruta del viaje. Hasta E6-1 (Amazon Location) es la línea recta que une las paradas. */
    @JdbcTypeCode(SqlTypes.GEOGRAPHY)
    @Column(columnDefinition = "geography(LineString,4326)")
    private LineString route;

    @Column(name = "route_length_m")
    private Integer routeLengthM;

    @Column(name = "price_floor_cents")
    private Integer priceFloorCents;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime createdAt;

    @OneToMany(mappedBy = "trip", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("seq")
    private List<TripStop> stops = new ArrayList<>();

    @OneToMany(mappedBy = "trip", cascade = CascadeType.ALL, orphanRemoval = true)
    private Set<TripLoad> loads = new LinkedHashSet<>();

    protected Trip() {
    }

    public Trip(UUID orgId, UUID vehicleId, OffsetDateTime departureAt) {
        this.orgId = orgId;
        this.vehicleId = vehicleId;
        this.departureAt = departureAt;
    }

    public void setPlanning(Integer departureFlexMin, Integer maxDetourKm, Integer maxDetourMin,
            Integer priceFloorCents) {
        if (departureFlexMin != null) this.departureFlexMin = departureFlexMin;
        if (maxDetourKm != null) this.maxDetourKm = maxDetourKm;
        if (maxDetourMin != null) this.maxDetourMin = maxDetourMin;
        this.priceFloorCents = priceFloorCents;
    }

    public TripStop addStop(TripStop stop) {
        stops.add(stop);
        return stop;
    }

    public TripLoad addLoad(TripLoad load) {
        loads.add(load);
        return load;
    }

    /** Quita una carga y sus dos paradas (reserva cancelada); el borrado lo hace {@code orphanRemoval}. */
    public void removeLoad(TripLoad load) {
        loads.remove(load);
        stops.remove(load.getPickupStop());
        stops.remove(load.getDropoffStop());
    }

    /** Conductor asignado (miembro de la empresa) o {@code null} para quitarlo. */
    public void assignDriver(UUID driverId) {
        this.driverId = driverId;
    }

    public void setRoute(LineString route) {
        this.route = route;
    }

    public void changeStatus(TripStatus target) {
        if (!status.canChangeTo(target)) {
            throw new BusinessRuleException(
                    "No se puede pasar el viaje de '%s' a '%s'".formatted(status.value(), target.value()));
        }
        status = target;
    }

    public UUID getId() { return id; }
    public UUID getOrgId() { return orgId; }
    public UUID getVehicleId() { return vehicleId; }
    public UUID getDriverId() { return driverId; }
    public TripStatus getStatus() { return status; }
    public OffsetDateTime getDepartureAt() { return departureAt; }
    public int getDepartureFlexMin() { return departureFlexMin; }
    public int getMaxDetourKm() { return maxDetourKm; }
    public int getMaxDetourMin() { return maxDetourMin; }
    public LineString getRoute() { return route; }
    public Integer getRouteLengthM() { return routeLengthM; }
    public Integer getPriceFloorCents() { return priceFloorCents; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public List<TripStop> getStops() { return Collections.unmodifiableList(stops); }
    public Set<TripLoad> getLoads() { return Collections.unmodifiableSet(loads); }
}
