package logistica.juncan.legal;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface LegalDocumentRepository extends JpaRepository<LegalDocument, UUID> {

    /** La versión vigente de cada tipo: la última publicada. */
    @Query(value = """
            select distinct on (kind) * from legal_documents
            order by kind, published_at desc
            """, nativeQuery = true)
    List<LegalDocument> findCurrent();

    List<LegalDocument> findAllByOrderByPublishedAtDesc();

    boolean existsByKindAndVersion(String kind, String version);
}
