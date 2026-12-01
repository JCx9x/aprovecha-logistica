package logistica.juncan.chat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Conversación de una coincidencia (una por {@code match_id}); se crea al abrir el chat por primera vez. */
@Entity
@Table(name = "conversations")
public class Conversation {

    @Id
    private UUID id;

    @Column(name = "match_id", nullable = false, unique = true)
    private UUID matchId;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime createdAt;

    protected Conversation() {
    }

    public UUID getId() { return id; }
    public UUID getMatchId() { return matchId; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
}
