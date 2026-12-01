package logistica.juncan.chat;

import java.util.UUID;
import logistica.juncan.chat.ChatDtos.MessageResponse;

/**
 * Mensaje nuevo en un chat, publicado en la transacción que lo guarda. Tras confirmarse se
 * reenvía por WebSocket ({@link ChatBroadcaster}) y se avisa a la otra parte (E10-2).
 */
public record ChatMessagePosted(MessageResponse message, UUID recipientOrgId, String senderOrgName,
        UUID carrierOrgId, UUID tripId, UUID shipmentId) {
}
