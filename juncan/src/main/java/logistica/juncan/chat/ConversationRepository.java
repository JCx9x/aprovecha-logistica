package logistica.juncan.chat;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ConversationRepository extends JpaRepository<Conversation, UUID> {

    Optional<Conversation> findByMatchId(UUID matchId);

    /** Crea la conversación si no existe; dos aperturas simultáneas no chocan. */
    @Modifying
    @Query(value = "insert into conversations (match_id) values (:matchId) on conflict (match_id) do nothing",
            nativeQuery = true)
    void insertIfAbsent(@Param("matchId") UUID matchId);
}
