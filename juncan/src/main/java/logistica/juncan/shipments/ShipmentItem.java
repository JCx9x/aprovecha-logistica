package logistica.juncan.shipments;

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
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Línea de mercancía: {@code quantity} bultos iguales; {@code weightKg} es el peso total de la línea. */
@Entity
@Table(name = "shipment_items")
public class ShipmentItem {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shipment_id", nullable = false)
    private Shipment shipment;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "pallet_type")
    private PalletType pallet;

    @Column(nullable = false)
    private int quantity;

    @Column(name = "length_mm", nullable = false)
    private int lengthMm;

    @Column(name = "width_mm", nullable = false)
    private int widthMm;

    @Column(name = "height_mm", nullable = false)
    private int heightMm;

    @Column(name = "weight_kg", nullable = false)
    private int weightKg;

    @Column(nullable = false)
    private boolean stackable;

    @Column(nullable = false)
    private boolean fragile;

    protected ShipmentItem() {
    }

    public ShipmentItem(Shipment shipment, PalletType pallet, int quantity, int lengthMm, int widthMm, int heightMm,
            int weightKg, boolean stackable, boolean fragile) {
        this.shipment = shipment;
        this.pallet = pallet;
        this.quantity = quantity;
        this.lengthMm = lengthMm;
        this.widthMm = widthMm;
        this.heightMm = heightMm;
        this.weightKg = weightKg;
        this.stackable = stackable;
        this.fragile = fragile;
    }

    public UUID getId() { return id; }
    public PalletType getPallet() { return pallet; }
    public int getQuantity() { return quantity; }
    public int getLengthMm() { return lengthMm; }
    public int getWidthMm() { return widthMm; }
    public int getHeightMm() { return heightMm; }
    public int getWeightKg() { return weightKg; }
    public boolean isStackable() { return stackable; }
    public boolean isFragile() { return fragile; }
}
