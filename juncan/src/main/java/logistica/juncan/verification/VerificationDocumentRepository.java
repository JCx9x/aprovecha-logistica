package logistica.juncan.verification;

import java.util.List;
import java.util.Collection;
import java.util.UUID;
import logistica.juncan.organizations.VerificationStatus;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VerificationDocumentRepository extends JpaRepository<VerificationDocument, UUID> {

    List<VerificationDocument> findByOrgIdOrderByCreatedAtDesc(UUID orgId);

    List<VerificationDocument> findByOrgIdAndDocTypeInOrderByCreatedAtDesc(UUID orgId,
            Collection<String> docTypes);

    List<VerificationDocument> findByOrgIdIsNotNullAndStatusOrderByCreatedAtAsc(VerificationStatus status);
}
