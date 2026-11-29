package logistica.juncan.verification;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import logistica.juncan.organizations.CurrentUserService;
import logistica.juncan.organizations.OrgKind;
import logistica.juncan.organizations.Organization;
import logistica.juncan.organizations.OrganizationRepository;
import logistica.juncan.organizations.VerificationStatus;
import logistica.juncan.shared.BusinessRuleException;
import logistica.juncan.shared.AuditLogService;
import logistica.juncan.shared.ForbiddenException;
import logistica.juncan.shared.NotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@Transactional(readOnly = true)
public class VerificationService {

    private static final EnumSet<VerificationDocumentType> REQUIRED_DOCUMENTS = EnumSet.of(
            VerificationDocumentType.TAX_ID, VerificationDocumentType.TRANSPORT_LICENCE,
            VerificationDocumentType.GOODS_INSURANCE);

    private final VerificationDocumentRepository documents;
    private final OrganizationRepository organizations;
    private final CurrentUserService currentUser;
    private final VerificationDocumentStorage storage;
    private final AuditLogService auditLog;

    public VerificationService(VerificationDocumentRepository documents, OrganizationRepository organizations,
            CurrentUserService currentUser, VerificationDocumentStorage storage, AuditLogService auditLog) {
        this.documents = documents;
        this.organizations = organizations;
        this.currentUser = currentUser;
        this.storage = storage;
        this.auditLog = auditLog;
    }

    @Transactional
    public VerificationDocument upload(UUID orgId, String typeValue, MultipartFile file, LocalDate expiresOn) {
        Organization organization = requireCarrier(orgId);
        if (file == null || file.isEmpty()) {
            throw new BusinessRuleException("El documento no puede estar vacío");
        }
        if (expiresOn != null && expiresOn.isBefore(LocalDate.now(ZoneOffset.UTC))) {
            throw new BusinessRuleException("La fecha de caducidad no puede estar en el pasado");
        }
        VerificationDocumentType type = VerificationDocumentType.fromValue(typeValue);
        if (!type.isCarrierDocument()) {
            throw new BusinessRuleException("Este endpoint solo admite documentos de empresa transportista");
        }
        String originalFilename = file.getOriginalFilename() == null || file.getOriginalFilename().isBlank()
                ? "documento"
                : file.getOriginalFilename();
        String contentType = file.getContentType() == null ? "application/octet-stream" : file.getContentType();
        String storagePath = storage.store(orgId, file);
        VerificationDocument document = new VerificationDocument(orgId, currentUser.currentUserId(), type,
                storagePath, originalFilename, contentType, file.getSize(), expiresOn);
        organization.updateVerification(VerificationStatus.PENDING);
        VerificationDocument saved = documents.saveAndFlush(document);
        auditLog.record(currentUser.currentUserId(), "verification_document_uploaded", "verification_document",
                saved.getId(), Map.of("orgId", orgId, "docType", type.value()));
        return saved;
    }

    @Transactional
    public List<VerificationDocument> listForOrganization(UUID orgId) {
        requireCarrier(orgId);
        List<VerificationDocument> result = documents.findByOrgIdAndDocTypeInOrderByCreatedAtDesc(orgId,
                REQUIRED_DOCUMENTS.stream().map(VerificationDocumentType::value).toList());
        expireAndRecalculate(orgId, result);
        return result;
    }

    @Transactional
    public List<VerificationDocumentView> listForOperator(VerificationStatus status) {
        requireOperator();
        List<VerificationDocument> result = documents.findByOrgIdIsNotNullAndStatusOrderByCreatedAtAsc(status);
        result.forEach(this::expireIfNecessary);
        return result.stream()
                .filter(document -> document.getStatus() == status)
                .map(document -> new VerificationDocumentView(document,
                        organizations.findById(document.getOrgId()).orElseThrow()))
                .toList();
    }

    @Transactional
    public VerificationDocument approve(UUID documentId) {
        requireOperator();
        VerificationDocument document = get(documentId);
        expireIfNecessary(document);
        if (document.getStatus() != VerificationStatus.PENDING) {
            throw new BusinessRuleException("Solo se pueden aprobar documentos pendientes");
        }
        document.approve(currentUser.currentUserId(), OffsetDateTime.now(ZoneOffset.UTC));
        VerificationDocument saved = documents.saveAndFlush(document);
        recalculateOrganization(document.getOrgId());
        auditLog.record(currentUser.currentUserId(), "verification_document_approved", "verification_document",
                saved.getId(), Map.of("orgId", document.getOrgId(), "docType", document.getDocType().value()));
        return saved;
    }

    @Transactional
    public VerificationDocument reject(UUID documentId, String reason) {
        requireOperator();
        VerificationDocument document = get(documentId);
        expireIfNecessary(document);
        if (document.getStatus() != VerificationStatus.PENDING) {
            throw new BusinessRuleException("Solo se pueden rechazar documentos pendientes");
        }
        document.reject(currentUser.currentUserId(), OffsetDateTime.now(ZoneOffset.UTC), reason.trim());
        VerificationDocument saved = documents.saveAndFlush(document);
        recalculateOrganization(document.getOrgId());
        auditLog.record(currentUser.currentUserId(), "verification_document_rejected", "verification_document",
                saved.getId(), Map.of("orgId", document.getOrgId(), "docType", document.getDocType().value(),
                        "reason", reason.trim()));
        return saved;
    }

    private Organization requireCarrier(UUID orgId) {
        Organization organization = organizations.findById(orgId)
                .orElseThrow(() -> new NotFoundException("Empresa", orgId));
        if (organization.getKind() != OrgKind.CARRIER && organization.getKind() != OrgKind.BOTH) {
            throw new BusinessRuleException("Solo las empresas transportistas necesitan verificación documental");
        }
        return organization;
    }

    private VerificationDocument get(UUID id) {
        return documents.findById(id).orElseThrow(() -> new NotFoundException("Documento de verificación", id));
    }

    private void requireOperator() {
        if (!currentUser.isOperator()) {
            throw new ForbiddenException("Solo los operadores pueden revisar verificaciones");
        }
    }

    private void expireAndRecalculate(UUID orgId, List<VerificationDocument> result) {
        result.forEach(this::expireIfNecessary);
        recalculateOrganization(orgId);
    }

    private void expireIfNecessary(VerificationDocument document) {
        if (document.getExpiresOn() != null
                && document.getExpiresOn().isBefore(LocalDate.now(ZoneOffset.UTC))) {
            document.markExpired();
        }
    }

    private void recalculateOrganization(UUID orgId) {
        List<VerificationDocument> all = documents.findByOrgIdAndDocTypeInOrderByCreatedAtDesc(orgId,
                REQUIRED_DOCUMENTS.stream().map(VerificationDocumentType::value).toList());
        all.forEach(this::expireIfNecessary);
        Map<VerificationDocumentType, VerificationDocument> latest = all.stream()
                .collect(Collectors.toMap(VerificationDocument::getDocType, Function.identity(), (first, ignored) -> first,
                        () -> new EnumMap<>(VerificationDocumentType.class)));
        VerificationStatus next;
        if (latest.values().stream().anyMatch(document -> document.getStatus() == VerificationStatus.REJECTED)) {
            next = VerificationStatus.REJECTED;
        } else if (latest.values().stream().anyMatch(document -> document.getStatus() == VerificationStatus.EXPIRED)) {
            next = VerificationStatus.EXPIRED;
        } else if (latest.size() == REQUIRED_DOCUMENTS.size()
                && latest.values().stream().allMatch(document -> document.getStatus() == VerificationStatus.VERIFIED)) {
            next = VerificationStatus.VERIFIED;
        } else {
            next = VerificationStatus.PENDING;
        }
        Organization organization = organizations.findById(orgId).orElseThrow();
        organization.updateVerification(next);
    }

    public record VerificationDocumentView(VerificationDocument document, Organization organization) {
    }
}
