package logistica.juncan.invitations;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "driver_invitations")
public class DriverInvitation {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @Column(name = "org_id", nullable = false) private UUID orgId;
    @Column(name = "invited_email") private String invitedEmail;
    @Column(name = "token_hash", nullable = false, unique = true) private String tokenHash;
    @Column(name = "expires_at", nullable = false) private OffsetDateTime expiresAt;
    @Column(name = "created_by", nullable = false) private UUID createdBy;
    @Column(name = "accepted_by") private UUID acceptedBy;
    @Column(name = "accepted_at") private OffsetDateTime acceptedAt;
    @Column(name = "revoked_at") private OffsetDateTime revokedAt;
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false) private OffsetDateTime createdAt;
    protected DriverInvitation() {}
    public DriverInvitation(UUID orgId, String invitedEmail, String tokenHash, OffsetDateTime expiresAt, UUID createdBy) {
        this.orgId = orgId; this.invitedEmail = invitedEmail; this.tokenHash = tokenHash; this.expiresAt = expiresAt; this.createdBy = createdBy;
    }
    public UUID getId() { return id; }
    public UUID getOrgId() { return orgId; }
    public String getInvitedEmail() { return invitedEmail; }
    public String getTokenHash() { return tokenHash; }
    public OffsetDateTime getExpiresAt() { return expiresAt; }
    public UUID getCreatedBy() { return createdBy; }
    public UUID getAcceptedBy() { return acceptedBy; }
    public OffsetDateTime getAcceptedAt() { return acceptedAt; }
    public OffsetDateTime getRevokedAt() { return revokedAt; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public boolean expired() { return expiresAt.isBefore(OffsetDateTime.now()); }
    public DriverInvitationStatus status() {
        if (acceptedAt != null) return DriverInvitationStatus.ACCEPTED;
        if (revokedAt != null) return DriverInvitationStatus.REVOKED;
        return expired() ? DriverInvitationStatus.EXPIRED : DriverInvitationStatus.PENDING;
    }
    public void revoke() { revokedAt = OffsetDateTime.now(); }
    public void accept(UUID userId) { acceptedBy = userId; acceptedAt = OffsetDateTime.now(); }
}
