package logistica.juncan.organizations;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Usuario dentro de una empresa con un rol. */
@Entity
@Table(name = "memberships")
@IdClass(Membership.Key.class)
public class Membership {

    @Id
    @Column(name = "user_id")
    private UUID userId;

    @Id
    @Column(name = "org_id")
    private UUID orgId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "member_role")
    private MemberRole role;

    protected Membership() {
    }

    Membership(UUID userId, UUID orgId, MemberRole role) {
        this.userId = userId;
        this.orgId = orgId;
        this.role = role;
    }

    public UUID getUserId() { return userId; }
    public UUID getOrgId() { return orgId; }
    public MemberRole getRole() { return role; }

    /** Clave compuesta (user_id, org_id). */
    public static class Key implements Serializable {
        private UUID userId;
        private UUID orgId;

        public Key() {
        }

        public Key(UUID userId, UUID orgId) {
            this.userId = userId;
            this.orgId = orgId;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Key k && Objects.equals(userId, k.userId) && Objects.equals(orgId, k.orgId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(userId, orgId);
        }
    }
}
