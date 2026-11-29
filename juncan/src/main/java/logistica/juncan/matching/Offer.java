package logistica.juncan.matching;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.UUID;
import logistica.juncan.shared.BusinessRuleException;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Ronda de negociación sobre una coincidencia: importe en céntimos, autor y caducidad (E8-2). */
@Entity
@Table(name = "offers")
public class Offer {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "match_id", nullable = false)
    private UUID matchId;

    @Column(name = "made_by_org", nullable = false)
    private UUID madeByOrg;

    @Column(name = "made_by_user", nullable = false)
    private UUID madeByUser;

    @Column(name = "amount_cents", nullable = false)
    private int amountCents;

    private String conditions;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "offer_status")
    private OfferStatus status = OfferStatus.PENDING;

    @Column(name = "expires_at", nullable = false)
    private OffsetDateTime expiresAt;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime createdAt;

    protected Offer() {
    }

    Offer(UUID matchId, UUID madeByOrg, UUID madeByUser, int amountCents, String conditions,
            OffsetDateTime expiresAt) {
        this.matchId = matchId;
        this.madeByOrg = madeByOrg;
        this.madeByUser = madeByUser;
        this.amountCents = amountCents;
        this.conditions = conditions;
        this.expiresAt = expiresAt;
    }

    boolean isPending() {
        return status == OfferStatus.PENDING;
    }

    void changeStatus(OfferStatus target) {
        if (status != OfferStatus.PENDING) {
            throw new BusinessRuleException("La oferta ya no está pendiente (estado '%s')".formatted(status.value()));
        }
        status = target;
    }

    public UUID getId() { return id; }
    public UUID getMatchId() { return matchId; }
    public UUID getMadeByOrg() { return madeByOrg; }
    public UUID getMadeByUser() { return madeByUser; }
    public int getAmountCents() { return amountCents; }
    public String getConditions() { return conditions; }
    public OfferStatus getStatus() { return status; }
    public OffsetDateTime getExpiresAt() { return expiresAt; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
}
