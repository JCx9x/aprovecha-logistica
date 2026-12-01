package logistica.juncan.chat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Mensaje del chat. {@code senderOrgId} es la empresa desde la que se escribe (la del
 * {@code orgId} de la ruta) y decide de qué lado sale; {@code readAt} lo marca la otra parte.
 * Los adjuntos ({@code attachment_path}) quedan para más adelante.
 */
@Entity
@Table(name = "messages")
public class Message {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "conversation_id", nullable = false)
    private UUID conversationId;

    @Column(name = "sender_id", nullable = false)
    private UUID senderId;

    @Column(name = "sender_org_id", nullable = false)
    private UUID senderOrgId;

    private String body;

    @Column(name = "attachment_path")
    private String attachmentPath;

    @Column(name = "read_at")
    private OffsetDateTime readAt;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime createdAt;

    protected Message() {
    }

    Message(UUID conversationId, UUID senderId, UUID senderOrgId, String body) {
        this.conversationId = conversationId;
        this.senderId = senderId;
        this.senderOrgId = senderOrgId;
        this.body = body;
    }

    public Long getId() { return id; }
    public UUID getConversationId() { return conversationId; }
    public UUID getSenderId() { return senderId; }
    public UUID getSenderOrgId() { return senderOrgId; }
    public String getBody() { return body; }
    public String getAttachmentPath() { return attachmentPath; }
    public OffsetDateTime getReadAt() { return readAt; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
}
