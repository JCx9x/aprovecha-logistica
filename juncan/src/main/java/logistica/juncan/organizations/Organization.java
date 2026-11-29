package logistica.juncan.organizations;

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
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "organizations")
public class Organization {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "org_kind")
    private OrgKind kind;

    @Column(name = "legal_name", nullable = false)
    private String legalName;

    @Column(name = "tax_id", nullable = false, unique = true)
    private String taxId;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "country_code", nullable = false, length = 2)
    private String countryCode = "ES";

    @Column(name = "transport_licence")
    private String transportLicence;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "verification", nullable = false, columnDefinition = "verification_st")
    private VerificationStatus verification = VerificationStatus.PENDING;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime createdAt;

    protected Organization() {
    }

    public Organization(OrgKind kind, String legalName, String taxId, String countryCode, String transportLicence) {
        this.kind = kind;
        this.legalName = legalName;
        this.taxId = taxId;
        if (countryCode != null) {
            this.countryCode = countryCode;
        }
        this.transportLicence = transportLicence;
    }

    public UUID getId() { return id; }
    public OrgKind getKind() { return kind; }
    public String getLegalName() { return legalName; }
    public String getTaxId() { return taxId; }
    public String getCountryCode() { return countryCode; }
    public String getTransportLicence() { return transportLicence; }
    public VerificationStatus getVerification() { return verification; }
    public OffsetDateTime getCreatedAt() { return createdAt; }

    /** Actualiza el estado agregado a partir de la revisión de sus documentos. */
    public void updateVerification(VerificationStatus verification) {
        this.verification = verification;
    }
}
