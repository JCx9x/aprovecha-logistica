package logistica.juncan.legal;

import java.sql.Timestamp;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import logistica.juncan.legal.LegalDtos.CurrentDocumentResponse;
import logistica.juncan.legal.LegalDtos.LegalStatusResponse;
import logistica.juncan.legal.LegalDtos.PublishRequest;
import logistica.juncan.legal.LegalDtos.PublishedDocumentResponse;
import logistica.juncan.organizations.CurrentUserService;
import logistica.juncan.shared.BusinessRuleException;
import logistica.juncan.shared.ForbiddenException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Condiciones legales versionadas y su aceptación expresa. Cada persona tiene que haber aceptado
 * la versión vigente de cada documento ({@link #KINDS}); mientras no lo haga, la API responde
 * {@code 428} (ver {@code config.LegalAcceptanceInterceptor}). El operador publica versiones nuevas
 * sin desplegar.
 */
@Service
@Transactional(readOnly = true)
public class LegalService {

    /** Tipos de documento, en el orden en que se muestran. */
    public static final List<String> KINDS = List.of("terms", "privacy");
    public static final String TERMS = "terms";

    private static final String CURRENT_IDS = """
            select distinct on (kind) id from legal_documents
            order by kind, published_at desc
            """;

    private final LegalDocumentRepository documents;
    private final JdbcTemplate jdbc;
    private final CurrentUserService currentUser;

    public LegalService(LegalDocumentRepository documents, JdbcTemplate jdbc, CurrentUserService currentUser) {
        this.documents = documents;
        this.jdbc = jdbc;
        this.currentUser = currentUser;
    }

    /** Versión vigente de un tipo de documento (la reserva guarda la de las condiciones de uso). */
    public String currentVersion(String kind) {
        return documents.findCurrent().stream()
                .filter(d -> d.getKind().equals(kind))
                .map(LegalDocument::getVersion)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No hay ninguna versión publicada de " + kind));
    }

    /** La persona tiene alguna versión vigente sin aceptar. */
    public boolean hasPending(UUID userId) {
        Boolean pending = jdbc.queryForObject("select exists (select 1 from (" + CURRENT_IDS + ") d "
                + "where not exists (select 1 from legal_acceptances a where a.document_id = d.id and a.user_id = ?))",
                Boolean.class, userId);
        return Boolean.TRUE.equals(pending);
    }

    /** Documentos vigentes y si la persona actual los ha aceptado. */
    @Transactional
    public LegalStatusResponse status() {
        return statusOf(currentUser.currentUserId());
    }

    /**
     * Registra la aceptación expresa de esas versiones, con la IP y el navegador de la petición.
     * Solo se aceptan versiones vigentes: si el operador acaba de publicar otra, {@code 422} y hay
     * que volver a leerla. Aceptar dos veces la misma versión no cambia la fecha de la primera.
     */
    @Transactional
    public LegalStatusResponse accept(List<UUID> documentIds, String ipAddress, String userAgent) {
        UUID userId = currentUser.currentUserId();
        Set<UUID> current = documents.findCurrent().stream().map(LegalDocument::getId).collect(Collectors.toSet());
        if (!current.containsAll(documentIds)) {
            throw new BusinessRuleException(
                    "Alguno de los documentos ya no es la versión vigente: vuelve a cargarlos y léelos de nuevo");
        }
        for (UUID documentId : Set.copyOf(documentIds)) {
            jdbc.update("""
                    insert into legal_acceptances (user_id, document_id, ip_address, user_agent)
                    values (?, ?, ?, ?) on conflict do nothing
                    """, userId, documentId, ipAddress, truncate(userAgent, 500));
        }
        return statusOf(userId);
    }

    /** Todas las versiones publicadas, de la más reciente a la más antigua. Solo el operador. */
    public List<PublishedDocumentResponse> history() {
        requireOperator();
        Set<UUID> current = documents.findCurrent().stream().map(LegalDocument::getId).collect(Collectors.toSet());
        Map<UUID, Long> counts = new HashMap<>();
        jdbc.query("select document_id, count(*) from legal_acceptances group by document_id",
                rs -> { counts.put(rs.getObject(1, UUID.class), rs.getLong(2)); });
        return documents.findAllByOrderByPublishedAtDesc().stream()
                .map(d -> new PublishedDocumentResponse(d.getId(), d.getKind(), d.getVersion(), d.getTitle(),
                        d.getBody(), d.getPublishedAt(), current.contains(d.getId()), counts.getOrDefault(d.getId(), 0L)))
                .toList();
    }

    /**
     * Publica una versión nueva, que pasa a ser la vigente al momento: desde ese instante todos
     * tienen que aceptarla antes de seguir. Solo el operador.
     */
    @Transactional
    public PublishedDocumentResponse publish(PublishRequest request) {
        requireOperator();
        String version = request.version().strip();
        if (documents.existsByKindAndVersion(request.kind(), version)) {
            throw new BusinessRuleException("Ya existe la versión «" + version + "» de ese documento");
        }
        LegalDocument saved = documents.saveAndFlush(new LegalDocument(request.kind(), version,
                request.title().strip(), request.body().strip(), currentUser.currentUserId()));
        return new PublishedDocumentResponse(saved.getId(), saved.getKind(), saved.getVersion(), saved.getTitle(),
                saved.getBody(), saved.getPublishedAt(), true, 0);
    }

    private LegalStatusResponse statusOf(UUID userId) {
        Map<UUID, OffsetDateTime> accepted = new HashMap<>();
        jdbc.query("select document_id, accepted_at from legal_acceptances where user_id = ?",
                rs -> {
                    Timestamp at = rs.getTimestamp(2);
                    accepted.put(rs.getObject(1, UUID.class), at.toInstant().atOffset(ZoneOffset.UTC));
                }, userId);
        List<CurrentDocumentResponse> current = documents.findCurrent().stream()
                .sorted(Comparator.comparingInt(d -> KINDS.indexOf(d.getKind())))
                .map(d -> new CurrentDocumentResponse(d.getId(), d.getKind(), d.getVersion(), d.getTitle(),
                        d.getBody(), d.getPublishedAt(), accepted.get(d.getId())))
                .toList();
        return new LegalStatusResponse(current.stream().anyMatch(d -> d.acceptedAt() == null), current);
    }

    private void requireOperator() {
        if (!currentUser.isOperator()) {
            throw new ForbiddenException("Solo el operador gestiona las condiciones legales");
        }
    }

    private static String truncate(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }
}
