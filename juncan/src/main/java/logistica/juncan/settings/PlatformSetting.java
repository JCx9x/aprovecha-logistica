package logistica.juncan.settings;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

/** Valor de un {@link Setting} cambiado por el operador (sin fila, vale el de las propiedades). */
@Entity
@Table(name = "platform_settings")
public class PlatformSetting {

    @Id
    private String key;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal value;

    @Column(name = "updated_by")
    private UUID updatedBy;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected PlatformSetting() {
    }

    public PlatformSetting(String key) {
        this.key = key;
    }

    public void change(BigDecimal value, UUID updatedBy) {
        this.value = value;
        this.updatedBy = updatedBy;
        this.updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    public String getKey() { return key; }
    public BigDecimal getValue() { return value; }
    public UUID getUpdatedBy() { return updatedBy; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
}
