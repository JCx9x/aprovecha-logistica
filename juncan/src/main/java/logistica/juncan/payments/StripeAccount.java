package logistica.juncan.payments;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import logistica.juncan.payments.StripeApi.AccountState;

/**
 * Cuenta Express de Stripe Connect de una empresa transportista ({@code stripe_accounts}). La crea
 * el onboarding (E9-1) y su estado lo actualizan el webhook {@code account.updated} y la consulta
 * a Stripe al volver del onboarding.
 */
@Entity
@Table(name = "stripe_accounts")
public class StripeAccount {

    @Id
    @Column(name = "org_id")
    private UUID orgId;

    @Column(name = "stripe_account_id", nullable = false, unique = true)
    private String stripeAccountId;

    @Column(name = "details_submitted", nullable = false)
    private boolean detailsSubmitted;

    @Column(name = "transfers_active", nullable = false)
    private boolean transfersActive;

    @Column(name = "payouts_enabled", nullable = false)
    private boolean payoutsEnabled;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt = OffsetDateTime.now(ZoneOffset.UTC);

    protected StripeAccount() {
    }

    StripeAccount(UUID orgId, String stripeAccountId) {
        this.orgId = orgId;
        this.stripeAccountId = stripeAccountId;
    }

    /** Puede recibir transferencias y cobrarlas en su banco: ya se le pueden aceptar ofertas. */
    public boolean isReady() {
        return transfersActive && payoutsEnabled;
    }

    void update(AccountState state) {
        this.detailsSubmitted = state.detailsSubmitted();
        this.transfersActive = state.transfersActive();
        this.payoutsEnabled = state.payoutsEnabled();
        this.updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    public UUID getOrgId() { return orgId; }
    public String getStripeAccountId() { return stripeAccountId; }
    public boolean isDetailsSubmitted() { return detailsSubmitted; }
    public boolean isTransfersActive() { return transfersActive; }
    public boolean isPayoutsEnabled() { return payoutsEnabled; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
}
