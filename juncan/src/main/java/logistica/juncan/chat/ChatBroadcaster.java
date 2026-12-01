package logistica.juncan.chat;

import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** Reenvía cada mensaje guardado a los suscritos a {@code /topic/matches/{matchId}}, tras confirmarse. */
@Component
class ChatBroadcaster {

    static final String TOPIC_PREFIX = "/topic/matches/";

    private final SimpMessagingTemplate template;

    ChatBroadcaster(SimpMessagingTemplate template) {
        this.template = template;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void onPosted(ChatMessagePosted event) {
        template.convertAndSend(TOPIC_PREFIX + event.message().matchId(), event.message());
    }
}
