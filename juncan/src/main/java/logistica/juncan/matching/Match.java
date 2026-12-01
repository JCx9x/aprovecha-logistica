package logistica.juncan.matching;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Coincidencia viaje × mercancía. {@code fromLegIdx..toLegIdx} son los tramos del viaje que
 * ocuparía la mercancía; {@code detourM} es el desvío estimado.
 */
@Entity
@Table(name = "matches")
public class Match {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "trip_id", nullable = false)
    private UUID tripId;

    @Column(name = "shipment_id", nullable = false)
    private UUID shipmentId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "match_origin")
    private MatchOrigin origin;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "match_status")
    private MatchStatus status = MatchStatus.SUGGESTED;

    @Column(name = "from_leg_idx", nullable = false)
    private int fromLegIdx;

    @Column(name = "to_leg_idx", nullable = false)
    private int toLegIdx;

    @Column(name = "detour_m")
    private Integer detourM;

    @Column(name = "detour_s")
    private Integer detourS;

    @Column(precision = 5, scale = 2)
    private BigDecimal score;

    @Column(name = "created_by")
    private UUID createdBy;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime createdAt;

    protected Match() {
    }

    static Match auto(UUID tripId, UUID shipmentId, int fromLegIdx, int toLegIdx, int detourM, BigDecimal score) {
        Match m = new Match();
        m.tripId = tripId;
        m.shipmentId = shipmentId;
        m.origin = MatchOrigin.AUTO;
        m.fromLegIdx = fromLegIdx;
        m.toLegIdx = toLegIdx;
        m.detourM = detourM;
        m.score = score;
        return m;
    }

    /** Coincidencia creada a mano por el operador (E5-2). */
    static Match manual(UUID tripId, UUID shipmentId, int fromLegIdx, int toLegIdx, int detourM, BigDecimal score,
            UUID operatorId) {
        Match m = auto(tripId, shipmentId, fromLegIdx, toLegIdx, detourM, score);
        m.origin = MatchOrigin.MANUAL;
        m.createdBy = operatorId;
        return m;
    }

    /** Una oferta abre la negociación; aceptarla la cierra. */
    void startNegotiation() {
        if (status == MatchStatus.SUGGESTED || status == MatchStatus.CONTACTED) {
            status = MatchStatus.NEGOTIATING;
        }
    }

    void accept() {
        status = MatchStatus.ACCEPTED;
    }

    /** Se canceló la reserva que nació de esta coincidencia (E9-4). */
    void reject() {
        status = MatchStatus.REJECTED;
    }

    boolean isClosed() {
        return status == MatchStatus.ACCEPTED || status == MatchStatus.REJECTED || status == MatchStatus.EXPIRED;
    }

    public UUID getId() { return id; }
    public UUID getTripId() { return tripId; }
    public UUID getShipmentId() { return shipmentId; }
    public MatchOrigin getOrigin() { return origin; }
    public MatchStatus getStatus() { return status; }
    public int getFromLegIdx() { return fromLegIdx; }
    public int getToLegIdx() { return toLegIdx; }
    public Integer getDetourM() { return detourM; }
    public Integer getDetourS() { return detourS; }
    public BigDecimal getScore() { return score; }
    public UUID getCreatedBy() { return createdBy; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
}
