package logistica.juncan.verification;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;
import logistica.juncan.organizations.VerificationStatus;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "verification_documents")
public class VerificationDocument {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "org_id", nullable = false)
    private UUID orgId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "doc_type", nullable = false)
    private String docType;

    @Column(name = "storage_path", nullable = false)
    private String storagePath;

    @Column(name = "original_filename", nullable = false)
    private String originalFilename;

    @Column(name = "content_type", nullable = false)
    private String contentType;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Column(name = "expires_on")
    private LocalDate expiresOn;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "verification_st")
    private VerificationStatus status = VerificationStatus.PENDING;

    @Column(name = "reviewed_by")
    private UUID reviewedBy;

    @Column(name = "rejection_reason")
    private String rejectionReason;

    @Column(name = "reviewed_at")
    private OffsetDateTime reviewedAt;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime createdAt;

    protected VerificationDocument() {
    }

    public VerificationDocument(UUID orgId, UUID userId, VerificationDocumentType docType, String storagePath,
            String originalFilename, String contentType, long sizeBytes, LocalDate expiresOn) {
        this.orgId = orgId;
        this.userId = userId;
        this.docType = docType.value();
        this.storagePath = storagePath;
        this.originalFilename = originalFilename;
        this.contentType = contentType;
        this.sizeBytes = sizeBytes;
        this.expiresOn = expiresOn;
    }

    public void markExpired() {
        if (status == VerificationStatus.PENDING || status == VerificationStatus.VERIFIED) {
            status = VerificationStatus.EXPIRED;
        }
    }

    public void approve(UUID reviewer, OffsetDateTime reviewedAt) {
        status = VerificationStatus.VERIFIED;
        reviewedBy = reviewer;
        this.reviewedAt = reviewedAt;
        rejectionReason = null;
    }

    public void reject(UUID reviewer, OffsetDateTime reviewedAt, String reason) {
        status = VerificationStatus.REJECTED;
        reviewedBy = reviewer;
        this.reviewedAt = reviewedAt;
        rejectionReason = reason;
    }

    public UUID getId() { return id; }
    public UUID getOrgId() { return orgId; }
    public UUID getUserId() { return userId; }
    public VerificationDocumentType getDocType() { return VerificationDocumentType.fromValue(docType); }
    public String getStoragePath() { return storagePath; }
    public String getOriginalFilename() { return originalFilename; }
    public String getContentType() { return contentType; }
    public long getSizeBytes() { return sizeBytes; }
    public LocalDate getExpiresOn() { return expiresOn; }
    public VerificationStatus getStatus() { return status; }
    public UUID getReviewedBy() { return reviewedBy; }
    public String getRejectionReason() { return rejectionReason; }
    public OffsetDateTime getReviewedAt() { return reviewedAt; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
}
