package logistica.juncan.chat;

import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

/**
 * Chat en tiempo real (E10-1): STOMP sobre WebSocket en {@code /ws} con un broker simple en
 * memoria. El cliente solo se suscribe a {@code /topic/matches/{matchId}}; los mensajes se
 * envían por REST, que los guarda y valida.
 *
 * <p>El navegador no puede poner cabeceras en el handshake, así que {@code /ws} es público en
 * HTTP y el JWT va en la cabecera {@code Authorization} del frame {@code CONNECT}. Con la
 * seguridad desactivada (perfil {@code local}) no se pide. Con varias instancias del backend
 * habrá que cambiar el broker simple por uno compartido (p. ej. Amazon MQ o Redis).
 */
@Configuration
@EnableWebSocketMessageBroker
class ChatWebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private final List<String> allowedOrigins;
    private final boolean securityEnabled;
    private final ObjectProvider<JwtDecoder> jwtDecoder;
    private final ChatService chat;

    ChatWebSocketConfig(@Value("${app.cors.allowed-origins}") List<String> allowedOrigins,
            @Value("${app.security.enabled:true}") boolean securityEnabled, ObjectProvider<JwtDecoder> jwtDecoder,
            ChatService chat) {
        this.allowedOrigins = allowedOrigins;
        this.securityEnabled = securityEnabled;
        this.jwtDecoder = jwtDecoder;
        this.chat = chat;
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws").setAllowedOriginPatterns(allowedOrigins.toArray(String[]::new));
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/topic");
        registry.setApplicationDestinationPrefixes("/app");
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(new ChannelInterceptor() {
            @Override
            public Message<?> preSend(Message<?> message, MessageChannel channel) {
                StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
                if (accessor == null || accessor.getCommand() == null) {
                    return message;
                }
                switch (accessor.getCommand()) {
                    case CONNECT -> authenticate(accessor);
                    case SUBSCRIBE -> authorize(accessor);
                    case SEND -> throw new MessageDeliveryException("Los mensajes se envían por la API REST");
                    default -> {
                    }
                }
                return message;
            }
        });
    }

    private void authenticate(StompHeaderAccessor accessor) {
        if (!securityEnabled) {
            return;
        }
        String header = accessor.getFirstNativeHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            throw new MessageDeliveryException("Falta el token");
        }
        try {
            accessor.setUser(new JwtAuthenticationToken(jwtDecoder.getObject().decode(header.substring(7))));
        } catch (JwtException e) {
            throw new MessageDeliveryException("Token no válido");
        }
    }

    private void authorize(StompHeaderAccessor accessor) {
        String destination = accessor.getDestination();
        if (destination == null || !destination.startsWith(ChatBroadcaster.TOPIC_PREFIX)) {
            throw new MessageDeliveryException("Destino no permitido");
        }
        UUID matchId;
        try {
            matchId = UUID.fromString(destination.substring(ChatBroadcaster.TOPIC_PREFIX.length()));
        } catch (IllegalArgumentException e) {
            throw new MessageDeliveryException("Destino no permitido");
        }
        Authentication previous = SecurityContextHolder.getContext().getAuthentication();
        if (securityEnabled && !(accessor.getUser() instanceof JwtAuthenticationToken)) {
            throw new MessageDeliveryException("Conexión sin autenticar");
        }
        try {
            if (accessor.getUser() instanceof JwtAuthenticationToken token) {
                SecurityContextHolder.getContext().setAuthentication(token);
            }
            chat.requireSubscriber(matchId);
        } catch (RuntimeException e) {
            throw new MessageDeliveryException("No participas en esta coincidencia");
        } finally {
            SecurityContextHolder.getContext().setAuthentication(previous);
        }
    }
}
