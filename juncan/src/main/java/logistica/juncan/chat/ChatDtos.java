package logistica.juncan.chat;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public final class ChatDtos {

    private ChatDtos() {
    }

    public record PostMessageRequest(@NotBlank @Size(max = 2000) String body) {
    }

    /** {@code senderOrgId}: la web lo compara con su empresa activa para saber si el mensaje es suyo. */
    public record MessageResponse(long id, UUID matchId, UUID senderOrgId, String senderName, String body,
            OffsetDateTime createdAt, OffsetDateTime readAt) {
    }

    public record PartyResponse(UUID orgId, String legalName) {
    }

    /** Persona de la otra parte con su teléfono; solo cuando hay reserva. */
    public record ContactResponse(String fullName, String role, String phone) {
    }

    /**
     * Conversación de una coincidencia vista por una de sus partes. {@code contacts} va vacío hasta
     * que hay reserva ({@code bookingId}): el teléfono se muestra solo tras reservar (E10-1).
     */
    public record ConversationResponse(UUID matchId, UUID bookingId, PartyResponse counterpart,
            List<ContactResponse> contacts, long unread, List<MessageResponse> messages) {
    }
}
