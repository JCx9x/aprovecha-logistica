package logistica.juncan.legal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public final class LegalDtos {

    private LegalDtos() {
    }

    /**
     * Versión vigente de un documento y, para la persona que pregunta, cuándo la aceptó
     * ({@code null} si todavía no la ha aceptado).
     */
    public record CurrentDocumentResponse(UUID id, String kind, String version, String title, String body,
            OffsetDateTime publishedAt, OffsetDateTime acceptedAt) {
    }

    /** {@code pending}: hay alguna versión vigente sin aceptar y la API responde {@code 428}. */
    public record LegalStatusResponse(boolean pending, List<CurrentDocumentResponse> documents) {
    }

    /** Documentos (versiones concretas) que la persona acepta de forma expresa. */
    public record AcceptRequest(@NotEmpty List<@NotNull UUID> documentIds) {
    }

    /** Versión nueva que publica el operador; pasa a ser la vigente al momento. */
    public record PublishRequest(
            @NotBlank @Pattern(regexp = "terms|privacy") String kind,
            @NotBlank @Size(max = 60) String version,
            @NotBlank @Size(max = 200) String title,
            @NotBlank @Size(max = 200_000) String body) {
    }

    /** Una versión publicada, para el operador: si es la vigente y cuántas personas la han aceptado. */
    public record PublishedDocumentResponse(UUID id, String kind, String version, String title, String body,
            OffsetDateTime publishedAt, boolean current, long acceptances) {
    }
}
