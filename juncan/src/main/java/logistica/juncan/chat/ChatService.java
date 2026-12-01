package logistica.juncan.chat;

import jakarta.persistence.EntityManager;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import logistica.juncan.bookings.Booking;
import logistica.juncan.bookings.BookingService;
import logistica.juncan.chat.ChatDtos.ContactResponse;
import logistica.juncan.chat.ChatDtos.ConversationResponse;
import logistica.juncan.chat.ChatDtos.MessageResponse;
import logistica.juncan.chat.ChatDtos.PartyResponse;
import logistica.juncan.matching.MatchingService;
import logistica.juncan.matching.MatchingService.MatchView;
import logistica.juncan.organizations.CurrentUserService;
import logistica.juncan.organizations.MemberRole;
import logistica.juncan.organizations.OrganizationService;
import logistica.juncan.organizations.User;
import logistica.juncan.shared.ForbiddenException;
import logistica.juncan.shared.NotFoundException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Chat entre las dos partes de una coincidencia (E10-1): la empresa del viaje (transportista) y la
 * de la mercancía (cargador). Para cualquier otra empresa la coincidencia no existe ({@code 404}).
 * Los mensajes entran por REST y se reenvían en tiempo real por WebSocket
 * ({@link ChatBroadcaster}); el teléfono de la otra parte solo se muestra cuando hay reserva.
 */
@Service
@Transactional(readOnly = true)
public class ChatService {

    /** Mensajes que devuelve como mucho cada lectura. */
    static final int PAGE = 200;

    private final ConversationRepository conversations;
    private final MessageRepository messages;
    private final MatchingService matching;
    private final BookingService bookings;
    private final OrganizationService organizations;
    private final CurrentUserService currentUser;
    private final ApplicationEventPublisher publisher;
    private final EntityManager entityManager;

    public ChatService(ConversationRepository conversations, MessageRepository messages, MatchingService matching,
            BookingService bookings, OrganizationService organizations, CurrentUserService currentUser,
            ApplicationEventPublisher publisher, EntityManager entityManager) {
        this.entityManager = entityManager;
        this.conversations = conversations;
        this.messages = messages;
        this.matching = matching;
        this.bookings = bookings;
        this.organizations = organizations;
        this.currentUser = currentUser;
        this.publisher = publisher;
    }

    /** Coincidencia vista por una de sus partes, con la empresa de la otra. */
    private record Side(MatchView view, UUID orgId, UUID counterpartOrgId) {
    }

    @Transactional
    public ConversationResponse conversation(UUID orgId, UUID matchId) {
        Side side = side(orgId, matchId);
        Conversation conversation = open(matchId);
        List<Message> latest = new ArrayList<>(
                messages.findByConversationIdOrderByIdDesc(conversation.getId(), Limit.of(PAGE)));
        Collections.reverse(latest);
        // Una reserva cancelada vuelve a ocultar los teléfonos
        Optional<Booking> booking = bookings.findByMatch(matchId).filter(b -> b.getStatus().isActive());
        return new ConversationResponse(matchId, booking.map(Booking::getId).orElse(null),
                new PartyResponse(side.counterpartOrgId(),
                        organizations.get(side.counterpartOrgId()).getLegalName()),
                booking.isPresent() ? contacts(side) : List.of(),
                messages.countByConversationIdAndSenderOrgIdNotAndReadAtIsNull(conversation.getId(), orgId),
                toResponses(matchId, latest));
    }

    /** Mensajes posteriores a {@code afterId} (para recuperar los perdidos sin WebSocket). */
    @Transactional
    public List<MessageResponse> messagesAfter(UUID orgId, UUID matchId, long afterId) {
        side(orgId, matchId);
        Conversation conversation = open(matchId);
        return toResponses(matchId, messages.findByConversationIdAndIdGreaterThanOrderByIdAsc(conversation.getId(),
                afterId, Limit.of(PAGE)));
    }

    @Transactional
    public MessageResponse post(UUID orgId, UUID matchId, String body) {
        Side side = side(orgId, matchId);
        Conversation conversation = open(matchId);
        UUID userId = currentUser.currentUserId();
        Message message = messages.saveAndFlush(new Message(conversation.getId(), userId, orgId, body.trim()));
        // created_at lo rellena la base de datos
        entityManager.refresh(message);
        MessageResponse response = toResponses(matchId, List.of(message)).getFirst();
        publisher.publishEvent(new ChatMessagePosted(response, side.counterpartOrgId(),
                organizations.get(orgId).getLegalName(), side.view().trip().getOrgId(),
                side.view().trip().getId(), side.view().shipment().getId()));
        return response;
    }

    /** Marca como leídos los mensajes de la otra parte. */
    @Transactional
    public void markRead(UUID orgId, UUID matchId) {
        side(orgId, matchId);
        conversations.findByMatchId(matchId).ifPresent(c -> messages.markReadBy(c.getId(), orgId));
    }

    /**
     * Suscripción por WebSocket a {@code /topic/matches/{matchId}}: el usuario de la conexión tiene
     * que ser miembro de una de las dos partes. Si no, {@code 403} (la conexión STOMP recibe un error).
     */
    @Transactional
    public void requireSubscriber(UUID matchId) {
        MatchView view = matching.findInternal(matchId).orElseThrow(() -> new NotFoundException("Coincidencia", matchId));
        if (!organizations.currentUserBelongsToAny(view.trip().getOrgId(), view.shipment().getOrgId())) {
            throw new ForbiddenException("No participas en esta coincidencia");
        }
    }

    private Side side(UUID orgId, UUID matchId) {
        MatchView view = matching.get(orgId, matchId);
        UUID carrier = view.trip().getOrgId();
        UUID shipper = view.shipment().getOrgId();
        return new Side(view, orgId, orgId.equals(carrier) ? shipper : carrier);
    }

    private Conversation open(UUID matchId) {
        return conversations.findByMatchId(matchId).orElseGet(() -> {
            conversations.insertIfAbsent(matchId);
            return conversations.findByMatchId(matchId).orElseThrow();
        });
    }

    /**
     * Personas de la otra parte con teléfono: gestores y, si la otra parte es el transportista, el
     * conductor asignado al viaje.
     */
    private List<ContactResponse> contacts(Side side) {
        List<ContactResponse> result = new ArrayList<>();
        UUID driverId = side.counterpartOrgId().equals(side.view().trip().getOrgId())
                ? side.view().trip().getDriverId() : null;
        for (OrganizationService.MemberView m : organizations.members(side.counterpartOrgId())) {
            boolean driver = m.role() == MemberRole.DRIVER;
            if (m.user().getPhone() == null || (driver && !m.user().getId().equals(driverId))) {
                continue;
            }
            result.add(new ContactResponse(m.user().getFullName(), m.role().value(), m.user().getPhone()));
        }
        return result;
    }

    private List<MessageResponse> toResponses(UUID matchId, List<Message> list) {
        Map<UUID, String> names = new HashMap<>();
        return list.stream()
                .map(m -> new MessageResponse(m.getId(), matchId, m.getSenderOrgId(),
                        names.computeIfAbsent(m.getSenderId(),
                                id -> organizations.findUser(id).map(User::getFullName).orElse("")),
                        m.getBody(), m.getCreatedAt(), m.getReadAt()))
                .toList();
    }
}
