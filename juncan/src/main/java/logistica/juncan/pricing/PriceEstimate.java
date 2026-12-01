package logistica.juncan.pricing;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Precio recomendado de una coincidencia (E8-1, {@code price_estimates}) con sus entradas, para
 * poder explicarlo y calibrar la fórmula con el piloto. {@code inputs} guarda los parámetros de
 * la fórmula y los datos usados (trazabilidad completa).
 */
@Entity
@Table(name = "price_estimates")
public class PriceEstimate {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "match_id", nullable = false)
    private UUID matchId;

    @Column(name = "formula_version", nullable = false)
    private String formulaVersion;

    @Column(name = "extra_km", precision = 7, scale = 1)
    private BigDecimal extraKm;

    @Column(name = "extra_min")
    private Integer extraMin;

    /** {@code null}: sin dato de peajes (hasta tener rutas reales, E6-1). */
    @Column(name = "tolls_cents")
    private Integer tollsCents;

    @Column(name = "handling_cents")
    private Integer handlingCents;

    @Column(name = "space_share", precision = 5, scale = 4)
    private BigDecimal spaceShare;

    @Column(name = "weight_share", precision = 5, scale = 4)
    private BigDecimal weightShare;

    @Column(name = "recommended_cents", nullable = false)
    private int recommendedCents;

    /** Precio de un camión dedicado: no se rellena hasta tener datos reales. */
    @Column(name = "dedicated_ref_cents")
    private Integer dedicatedRefCents;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> inputs;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime createdAt;

    protected PriceEstimate() {
    }

    PriceEstimate(UUID matchId, String formulaVersion, BigDecimal extraKm, int extraMin, int handlingCents,
            BigDecimal spaceShare, BigDecimal weightShare, int recommendedCents, Map<String, Object> inputs) {
        this.matchId = matchId;
        this.formulaVersion = formulaVersion;
        this.extraKm = extraKm;
        this.extraMin = extraMin;
        this.handlingCents = handlingCents;
        this.spaceShare = spaceShare;
        this.weightShare = weightShare;
        this.recommendedCents = recommendedCents;
        this.inputs = inputs;
    }

    public UUID getId() { return id; }
    public UUID getMatchId() { return matchId; }
    public String getFormulaVersion() { return formulaVersion; }
    public BigDecimal getExtraKm() { return extraKm; }
    public Integer getExtraMin() { return extraMin; }
    public Integer getTollsCents() { return tollsCents; }
    public Integer getHandlingCents() { return handlingCents; }
    public BigDecimal getSpaceShare() { return spaceShare; }
    public BigDecimal getWeightShare() { return weightShare; }
    public int getRecommendedCents() { return recommendedCents; }
    public Integer getDedicatedRefCents() { return dedicatedRefCents; }
    public Map<String, Object> getInputs() { return inputs; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
}
