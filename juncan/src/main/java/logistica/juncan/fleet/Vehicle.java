package logistica.juncan.fleet;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Vehículo de una empresa transportista. Entre módulos se referencia por id
 * ({@code orgId}), no con relaciones JPA, para mantener el monolito modular.
 */
@Entity
@Table(name = "vehicles")
public class Vehicle {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "org_id", nullable = false)
    private UUID orgId;

    @Column(nullable = false)
    private String plate;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "vehicle_type")
    private VehicleType type = VehicleType.CURTAINSIDER;

    @Column(name = "inner_length_mm", nullable = false)
    private int innerLengthMm = 13600;

    @Column(name = "inner_width_mm", nullable = false)
    private int innerWidthMm = 2450;

    @Column(name = "inner_height_mm", nullable = false)
    private int innerHeightMm = 2700;

    @Column(name = "payload_kg", nullable = false)
    private int payloadKg;

    @Column(name = "pallet_positions", nullable = false)
    private int palletPositions = 33;

    @Column(name = "volume_m3", nullable = false, precision = 6, scale = 2)
    private BigDecimal volumeM3;

    @Column(nullable = false)
    private boolean active = true;

    protected Vehicle() {
    }

    public Vehicle(UUID orgId, String plate, int payloadKg, BigDecimal volumeM3) {
        this.orgId = orgId;
        this.plate = plate;
        this.payloadKg = payloadKg;
        this.volumeM3 = volumeM3;
    }

    public void setInnerDimensions(Integer lengthMm, Integer widthMm, Integer heightMm) {
        if (lengthMm != null) innerLengthMm = lengthMm;
        if (widthMm != null) innerWidthMm = widthMm;
        if (heightMm != null) innerHeightMm = heightMm;
    }

    public void setPalletPositions(Integer positions) {
        if (positions != null) palletPositions = positions;
    }

    public UUID getId() { return id; }
    public UUID getOrgId() { return orgId; }
    public String getPlate() { return plate; }
    public VehicleType getType() { return type; }
    public int getInnerLengthMm() { return innerLengthMm; }
    public int getInnerWidthMm() { return innerWidthMm; }
    public int getInnerHeightMm() { return innerHeightMm; }
    public int getPayloadKg() { return payloadKg; }
    public int getPalletPositions() { return palletPositions; }
    public BigDecimal getVolumeM3() { return volumeM3; }
    public boolean isActive() { return active; }
}
