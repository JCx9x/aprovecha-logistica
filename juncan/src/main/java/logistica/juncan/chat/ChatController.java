package logistica.juncan.chat;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import logistica.juncan.chat.ChatDtos.ConversationResponse;
import logistica.juncan.chat.ChatDtos.MessageResponse;
import logistica.juncan.chat.ChatDtos.PostMessageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Chat de una coincidencia (E10-1). En tiempo real: STOMP en {@code /ws}, tema {@code /topic/matches/{matchId}}. */
@RestController
@RequestMapping("/api/organizations/{orgId}/matches/{matchId}")
public class ChatController {

    private final ChatService service;

    public ChatController(ChatService service) {
        this.service = service;
    }

    @GetMapping("/conversation")
    public ConversationResponse conversation(@PathVariable UUID orgId, @PathVariable UUID matchId) {
        return service.conversation(orgId, matchId);
    }

    @GetMapping("/messages")
    public List<MessageResponse> messages(@PathVariable UUID orgId, @PathVariable UUID matchId,
            @RequestParam(defaultValue = "0") long after) {
        return service.messagesAfter(orgId, matchId, after);
    }

    @PostMapping("/messages")
    @ResponseStatus(HttpStatus.CREATED)
    public MessageResponse post(@PathVariable UUID orgId, @PathVariable UUID matchId,
            @Valid @RequestBody PostMessageRequest request) {
        return service.post(orgId, matchId, request.body());
    }

    @PostMapping("/messages/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void read(@PathVariable UUID orgId, @PathVariable UUID matchId) {
        service.markRead(orgId, matchId);
    }
}
