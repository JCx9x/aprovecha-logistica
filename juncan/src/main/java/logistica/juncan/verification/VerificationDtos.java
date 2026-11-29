package logistica.juncan.verification;

import jakarta.validation.constraints.NotBlank;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;
import logistica.juncan.organizations.Organization;
import logistica.juncan.organizations.VerificationStatus;

public final class VerificationDtos {

    private VerificationDtos() {
    }

    public record DocumentResponse(UUID id, UUID orgId, VerificationDocumentType docType, String originalFilename,
            String contentType, long sizeBytes, LocalDate expiresOn, VerificationStatus status,
            String rejectionReason, OffsetDateTime reviewedAt, OffsetDateTime createdAt) {

        static DocumentResponse from(VerificationDocument document) {
            return new DocumentResponse(document.getId(), document.getOrgId(), document.getDocType(),
                    document.getOriginalFilename(), document.getContentType(), document.getSizeBytes(),
                    document.getExpiresOn(), document.getStatus(), document.getRejectionReason(),
                    document.getReviewedAt(), document.getCreatedAt());
        }
    }

    public record OperatorDocumentResponse(UUID id, UUID orgId, String legalName, String taxId,
            VerificationDocumentType docType, String originalFilename, String contentType, long sizeBytes,
            LocalDate expiresOn, VerificationStatus status, String rejectionReason, OffsetDateTime createdAt) {

        static OperatorDocumentResponse from(VerificationDocument document, Organization organization) {
            return new OperatorDocumentResponse(document.getId(), organization.getId(), organization.getLegalName(),
                    organization.getTaxId(), document.getDocType(), document.getOriginalFilename(),
                    document.getContentType(), document.getSizeBytes(), document.getExpiresOn(),
                    document.getStatus(), document.getRejectionReason(), document.getCreatedAt());
        }
    }

    public record RejectDocumentRequest(@NotBlank String reason) {
    }
}
