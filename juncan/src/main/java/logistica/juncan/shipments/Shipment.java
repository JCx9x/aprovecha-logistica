package logistica.juncan.shipments;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import logistica.juncan.shared.BusinessRuleException;
import org.hibernate.annotations.ColumnTransformer;
import org.hibernate.annotations.Formula;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.locationtech.jts.geom.Point;

/**
 * Mercancía publicada por un cargador. Las ventanas de recogida y entrega son {@code tstzrange}
 * en la BD: se escriben como literal de rango y se leen con {@code lower()} / {@code upper()}.
 */
@Entity
@Table(name = "shipments")
public class Shipment {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "org_id", nullable = false)
    private UUID orgId;

    @Column(name = "created_by", nullable = false)
    private UUID createdBy;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "shipment_status")
    private ShipmentStatus status = ShipmentStatus.DRAFT;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "goods_category")
    private GoodsCategory category = GoodsCategory.GENERAL_PALLETISED;

    @JdbcTypeCode(SqlTypes.GEOGRAPHY)
    @Column(name = "pickup_location", nullable = false, columnDefinition = "geography(Point,4326)")
    private Point pickupLocation;

    @Column(name = "pickup_address", nullable = false)
    private String pickupAddress;

    @ColumnTransformer(write = "?::tstzrange")
    @Column(name = "pickup_window", nullable = false, columnDefinition = "tstzrange")
    private String pickupWindow;

    @Formula("lower(pickup_window)")
    private OffsetDateTime pickupFrom;

    @Formula("upper(pickup_window)")
    private OffsetDateTime pickupTo;

    @JdbcTypeCode(SqlTypes.GEOGRAPHY)
    @Column(name = "dropoff_location", nullable = false, columnDefinition = "geography(Point,4326)")
    private Point dropoffLocation;

    @Column(name = "dropoff_address", nullable = false)
    private String dropoffAddress;

    @ColumnTransformer(write = "?::tstzrange")
    @Column(name = "dropoff_window", nullable = false, columnDefinition = "tstzrange")
    private String dropoffWindow;

    @Formula("lower(dropoff_window)")
    private OffsetDateTime dropoffFrom;

    @Formula("upper(dropoff_window)")
    private OffsetDateTime dropoffTo;

    @Column(name = "total_positions", nullable = false)
    private int totalPositions;

    @Column(name = "total_weight_kg", nullable = false)
    private int totalWeightKg;

    @Column(name = "total_volume_m3", nullable = false, precision = 6, scale = 2)
    private BigDecimal totalVolumeM3;

    @Column(name = "target_price_cents")
    private Integer targetPriceCents;

    private String notes;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime createdAt;

    @OneToMany(mappedBy = "shipment", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ShipmentItem> items = new ArrayList<>();

    protected Shipment() {
    }

    public Shipment(UUID orgId, UUID createdBy, Point pickupLocation, String pickupAddress, OffsetDateTime pickupFrom,
            OffsetDateTime pickupTo, Point dropoffLocation, String dropoffAddress, OffsetDateTime dropoffFrom,
            OffsetDateTime dropoffTo, Integer targetPriceCents, String notes) {
        this.orgId = orgId;
        this.createdBy = createdBy;
        this.pickupLocation = pickupLocation;
        this.pickupAddress = pickupAddress;
        this.pickupWindow = range(pickupFrom, pickupTo);
        this.dropoffLocation = dropoffLocation;
        this.dropoffAddress = dropoffAddress;
        this.dropoffWindow = range(dropoffFrom, dropoffTo);
        this.targetPriceCents = targetPriceCents;
        this.notes = notes;
    }

    /** Rango semiabierto {@code [desde, hasta)} en UTC. */
    private static String range(OffsetDateTime from, OffsetDateTime to) {
        return "[" + from.toInstant() + "," + to.toInstant() + ")";
    }

    public ShipmentItem addItem(ShipmentItem item) {
        items.add(item);
        return item;
    }

    void setTotals(int positions, int weightKg, BigDecimal volumeM3) {
        this.totalPositions = positions;
        this.totalWeightKg = weightKg;
        this.totalVolumeM3 = volumeM3;
    }

    public void changeStatus(ShipmentStatus target) {
        if (!status.canChangeTo(target)) {
            throw new BusinessRuleException(
                    "No se puede pasar la mercancía de '%s' a '%s'".formatted(status.value(), target.value()));
        }
        status = target;
    }

    public UUID getId() { return id; }
    public UUID getOrgId() { return orgId; }
    public UUID getCreatedBy() { return createdBy; }
    public ShipmentStatus getStatus() { return status; }
    public GoodsCategory getCategory() { return category; }
    public Point getPickupLocation() { return pickupLocation; }
    public String getPickupAddress() { return pickupAddress; }
    public OffsetDateTime getPickupFrom() { return pickupFrom; }
    public OffsetDateTime getPickupTo() { return pickupTo; }
    public Point getDropoffLocation() { return dropoffLocation; }
    public String getDropoffAddress() { return dropoffAddress; }
    public OffsetDateTime getDropoffFrom() { return dropoffFrom; }
    public OffsetDateTime getDropoffTo() { return dropoffTo; }
    public int getTotalPositions() { return totalPositions; }
    public int getTotalWeightKg() { return totalWeightKg; }
    public BigDecimal getTotalVolumeM3() { return totalVolumeM3; }
    public Integer getTargetPriceCents() { return targetPriceCents; }
    public String getNotes() { return notes; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public List<ShipmentItem> getItems() { return Collections.unmodifiableList(items); }
}
