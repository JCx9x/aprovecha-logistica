package logistica.juncan.chat;

import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MessageRepository extends JpaRepository<Message, Long> {

    /** Los últimos mensajes, del más reciente al más antiguo (el servicio les da la vuelta). */
    List<Message> findByConversationIdOrderByIdDesc(UUID conversationId, Limit limit);

    List<Message> findByConversationIdAndIdGreaterThanOrderByIdAsc(UUID conversationId, long afterId, Limit limit);

    long countByConversationIdAndSenderOrgIdNotAndReadAtIsNull(UUID conversationId, UUID orgId);

    /** Marca como leídos los mensajes de la otra parte. */
    @Modifying
    @Query("""
            update Message m set m.readAt = current_timestamp
            where m.conversationId = :conversationId and m.senderOrgId <> :orgId and m.readAt is null
            """)
    int markReadBy(@Param("conversationId") UUID conversationId, @Param("orgId") UUID orgId);
}
