package logistica.juncan.legal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

/**
 * Una versión de un documento legal (condiciones de uso o política de privacidad). No se edita:
 * un cambio de texto es una versión nueva, y la vigente de cada tipo es la última publicada.
 */
@Entity
@Table(name = "legal_documents")
public class LegalDocument {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private String kind;

    @Column(nullable = false)
    private String version;

    @Column(nullable = false)
    private String title;

    @Column(nullable = false)
    private String body;

    @Column(name = "published_at", nullable = false)
    private OffsetDateTime publishedAt;

    @Column(name = "published_by")
    private UUID publishedBy;

    protected LegalDocument() {
    }

    public LegalDocument(String kind, String version, String title, String body, UUID publishedBy) {
        this.kind = kind;
        this.version = version;
        this.title = title;
        this.body = body;
        this.publishedBy = publishedBy;
        this.publishedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    public UUID getId() { return id; }
    public String getKind() { return kind; }
    public String getVersion() { return version; }
    public String getTitle() { return title; }
    public String getBody() { return body; }
    public OffsetDateTime getPublishedAt() { return publishedAt; }
    public UUID getPublishedBy() { return publishedBy; }
}
