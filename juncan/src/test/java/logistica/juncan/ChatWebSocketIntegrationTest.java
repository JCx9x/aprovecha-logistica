package logistica.juncan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.lang.reflect.Type;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.messaging.converter.JacksonJsonMessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

/** Chat en tiempo real por STOMP (E10-1): solo las dos partes de la coincidencia reciben los mensajes. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ChatWebSocketIntegrationTest {

    @LocalServerPort
    int port;

    @Autowired
    MockMvc mvc;

    @MockitoBean
    JwtDecoder jwtDecoder;

    String carrierSub;
    String shipperSub;
    String carrier;
    String shipper;
    String matchId;

    private JwtRequestPostProcessor user(String sub) {
        // El mismo usuario por REST (MockMvc) y por WebSocket (token que decodifica el mock)
        when(jwtDecoder.decode("token-" + sub)).thenReturn(Jwt.withTokenValue("token-" + sub).header("alg", "none")
                .subject(sub).claim("email", sub + "@example.com").issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(600)).build());
        return jwt().jwt(j -> j.subject(sub).claim("email", sub + "@example.com"));
    }

    @BeforeEach
    void coincidencia() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        carrierSub = "ws-transportista-" + suffix;
        shipperSub = "ws-cargador-" + suffix;
        JwtRequestPostProcessor carrierUser = user(carrierSub);
        JwtRequestPostProcessor shipperUser = user(shipperSub);
        carrier = TestData.organization(mvc, carrierUser, "carrier");
        String vehicle = TestData.vehicle(mvc, carrierUser, carrier, 12);
        String tripId = TestData.trip(mvc, carrierUser, carrier, TripApiIntegrationTest.viajeAlbaceteCadiz(vehicle),
                true);
        shipper = TestData.organization(mvc, shipperUser, "shipper");
        String shipmentId = TestData.shipment(mvc, shipperUser, shipper, TestData.shipmentCordobaSevilla(), true);
        String body = mvc.perform(post("/api/organizations/{orgId}/shipments/{id}/matches/search", shipper,
                        shipmentId).with(shipperUser))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<String> ids = JsonPath.read(body, "$[?(@.trip.id == '" + tripId + "')].id");
        matchId = ids.getFirst();
    }

    private WebSocketStompClient client() {
        WebSocketStompClient client = new WebSocketStompClient(new StandardWebSocketClient());
        client.setMessageConverter(new JacksonJsonMessageConverter());
        return client;
    }

    private CompletableFuture<StompSession> connect(String token, StompSessionHandlerAdapter handler) {
        StompHeaders headers = new StompHeaders();
        if (token != null) {
            headers.add("Authorization", "Bearer " + token);
        }
        return client().connectAsync("ws://localhost:" + port + "/ws", new WebSocketHttpHeaders(), headers, handler);
    }

    @Test
    void laOtraParteRecibeElMensajeAlMomento() throws Exception {
        StompSession session = connect("token-" + carrierSub, new StompSessionHandlerAdapter() {
        }).get(5, TimeUnit.SECONDS);
        BlockingQueue<Map<String, Object>> received = new LinkedBlockingQueue<>();
        session.subscribe("/topic/matches/" + matchId, new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return Map.class;
            }

            @Override
            @SuppressWarnings("unchecked")
            public void handleFrame(StompHeaders headers, Object payload) {
                received.add((Map<String, Object>) payload);
            }
        });
        // El broker simple no confirma la suscripción (no manda RECEIPT): se le da margen
        Thread.sleep(500);

        mvc.perform(post("/api/organizations/{orgId}/matches/{matchId}/messages", shipper, matchId)
                        .with(jwt().jwt(j -> j.subject(shipperSub)))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"body\":\"Llego a las 9\"}"))
                .andExpect(status().isCreated());

        Map<String, Object> message = received.poll(5, TimeUnit.SECONDS);
        assertThat(message).isNotNull();
        assertThat(message).containsEntry("body", "Llego a las 9").containsEntry("senderOrgId", shipper)
                .containsEntry("matchId", matchId);
        session.disconnect();
    }

    @Test
    void unTerceroNoPuedeSuscribirse() throws Exception {
        String stranger = "ws-otro-" + UUID.randomUUID();
        user(stranger);
        CompletableFuture<String> error = new CompletableFuture<>();
        StompSessionHandlerAdapter handler = new StompSessionHandlerAdapter() {
            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                error.complete(headers.getFirst("message"));
            }

            @Override
            public void handleTransportError(StompSession session, Throwable exception) {
                error.complete("transport: " + exception.getMessage());
            }
        };
        StompSession session = connect("token-" + stranger, handler).get(5, TimeUnit.SECONDS);
        session.subscribe("/topic/matches/" + matchId, handler);
        assertThat(error.get(5, TimeUnit.SECONDS)).isNotBlank();
    }

    @Test
    void sinTokenNoConecta() {
        assertThatThrownBy(() -> connect(null, new StompSessionHandlerAdapter() {
        }).get(5, TimeUnit.SECONDS)).isInstanceOf(Exception.class);
    }
}
