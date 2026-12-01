package logistica.juncan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.UUID;
import logistica.juncan.notifications.EmailSender;
import logistica.juncan.notifications.PushSender;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Chat de una coincidencia (E10-1) y avisos por bandeja, email y push (E10-2). */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ChatAndNotificationApiIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @MockitoBean
    JwtDecoder jwtDecoder;

    @MockitoBean
    EmailSender email;

    @MockitoBean
    PushSender push;

    JwtRequestPostProcessor carrierUser;
    JwtRequestPostProcessor shipperUser;
    String carrierEmail;
    String shipperEmail;
    String carrier;
    String shipper;
    String tripId;
    String shipmentId;
    String matchId;

    private static JwtRequestPostProcessor user(String sub) {
        return jwt().jwt(j -> j.subject(sub).claim("email", sub + "@example.com").claim("name", "Persona " + sub));
    }

    @BeforeEach
    void coincidencia() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        carrierEmail = "transportista-" + suffix + "@example.com";
        shipperEmail = "cargador-" + suffix + "@example.com";
        carrierUser = user("transportista-" + suffix);
        shipperUser = user("cargador-" + suffix);
        when(push.send(anyString(), anyString(), anyString(), anyMap())).thenReturn(PushSender.Result.SENT);

        carrier = TestData.organization(mvc, carrierUser, "carrier");
        String vehicle = TestData.vehicle(mvc, carrierUser, carrier, 12);
        tripId = TestData.trip(mvc, carrierUser, carrier, TripApiIntegrationTest.viajeAlbaceteCadiz(vehicle), true);
        shipper = TestData.organization(mvc, shipperUser, "shipper");
        shipmentId = TestData.shipment(mvc, shipperUser, shipper, TestData.shipmentCordobaSevilla(), true);
        String body = mvc.perform(post("/api/organizations/{orgId}/shipments/{id}/matches/search", shipper,
                        shipmentId).with(shipperUser))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<String> ids = JsonPath.read(body, "$[?(@.trip.id == '" + tripId + "')].id");
        matchId = ids.getFirst();
    }

    private ResultActions say(JwtRequestPostProcessor auth, String orgId, String text) throws Exception {
        return mvc.perform(post("/api/organizations/{orgId}/matches/{matchId}/messages", orgId, matchId).with(auth)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"body\":\"%s\"}".formatted(text)));
    }

    private ResultActions offer(JwtRequestPostProcessor auth, String orgId, int cents) throws Exception {
        return mvc.perform(post("/api/organizations/{orgId}/matches/{matchId}/offers", orgId, matchId).with(auth)
                .contentType(MediaType.APPLICATION_JSON).content("{\"amountCents\":%d}".formatted(cents)));
    }

    private void registerDevice(JwtRequestPostProcessor auth, String token) throws Exception {
        mvc.perform(post("/api/me/push-devices").with(auth).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"%s\",\"platform\":\"android\"}".formatted(token)))
                .andExpect(status().isNoContent());
    }

    @Test
    void chatEntreLasDosPartes() throws Exception {
        String token = "fcm-" + UUID.randomUUID();
        registerDevice(carrierUser, token);

        String first = JsonPath.read(say(shipperUser, shipper, "¿Tenéis trampilla?")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.senderOrgId").value(shipper))
                .andExpect(jsonPath("$.senderName").value(org.hamcrest.Matchers.startsWith("Persona cargador-")))
                .andExpect(jsonPath("$.createdAt").exists())
                .andExpect(jsonPath("$.readAt").doesNotExist())
                .andReturn().getResponse().getContentAsString(), "$.id").toString();

        mvc.perform(get("/api/organizations/{orgId}/matches/{matchId}/conversation", carrier, matchId)
                        .with(carrierUser))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.counterpart.orgId").value(shipper))
                .andExpect(jsonPath("$.bookingId").doesNotExist())
                .andExpect(jsonPath("$.contacts.length()").value(0))
                .andExpect(jsonPath("$.unread").value(1))
                .andExpect(jsonPath("$.messages[0].body").value("¿Tenéis trampilla?"));

        say(carrierUser, carrier, "Sí, de 2 t").andExpect(status().isCreated());
        mvc.perform(post("/api/organizations/{orgId}/matches/{matchId}/messages/read", carrier, matchId)
                        .with(carrierUser))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/organizations/{orgId}/matches/{matchId}/messages", shipper, matchId)
                        .param("after", first).with(shipperUser))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].senderOrgId").value(carrier));
        mvc.perform(get("/api/organizations/{orgId}/matches/{matchId}/conversation", shipper, matchId)
                        .with(shipperUser))
                .andExpect(jsonPath("$.unread").value(1))
                .andExpect(jsonPath("$.messages[0].readAt").exists());

        // El transportista recibe el aviso en la bandeja y por push, pero no por email
        mvc.perform(get("/api/me/notifications").with(carrierUser))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].kind").value("chat_message"))
                .andExpect(jsonPath("$[0].title").value(org.hamcrest.Matchers.startsWith("Mensaje de Empresa")))
                .andExpect(jsonPath("$[0].link").value("/coincidencias/%s?viaje=%s".formatted(matchId, tripId)));
        verify(push, timeout(5000)).send(eq(token), contains("Mensaje de"), contains("¿Tenéis trampilla?"), anyMap());
        verify(email, after(300).never()).send(eq(carrierEmail), anyString(), anyString());
    }

    @Test
    void chatValidacionYPermisos() throws Exception {
        say(shipperUser, shipper, " ").andExpect(status().isBadRequest());

        JwtRequestPostProcessor stranger = user("otro-" + UUID.randomUUID());
        String other = TestData.organization(mvc, stranger, "shipper");
        // Desde su empresa, la coincidencia no existe; con la de otro, no es miembro
        mvc.perform(get("/api/organizations/{orgId}/matches/{matchId}/conversation", other, matchId).with(stranger))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/organizations/{orgId}/matches/{matchId}/conversation", carrier, matchId).with(stranger))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/organizations/{orgId}/matches/{matchId}/conversation", carrier, UUID.randomUUID())
                        .with(carrierUser))
                .andExpect(status().isNotFound());
    }

    @Test
    void ofertaYReservaAvisanALaOtraParte() throws Exception {
        String offerId = JsonPath.read(offer(shipperUser, shipper, 15000).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.id");

        mvc.perform(get("/api/me/notifications").with(carrierUser))
                .andExpect(jsonPath("$[0].kind").value("offer_received"))
                .andExpect(jsonPath("$[0].orgId").value(carrier))
                .andExpect(jsonPath("$[0].title").value(org.hamcrest.Matchers.startsWith("Nueva oferta: 150,00")));
        verify(email, timeout(5000)).send(eq(carrierEmail), contains("Nueva oferta"),
                contains("http://localhost:5173/coincidencias/" + matchId + "?viaje=" + tripId));
        // Quien oferta no recibe aviso de su propia oferta
        mvc.perform(get("/api/me/notifications/unread-count").with(shipperUser))
                .andExpect(jsonPath("$.count").value(0));

        // El cargador deja su teléfono, que el transportista verá tras reservar
        mvc.perform(put("/api/me/phone").with(shipperUser).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"+34 600 000 000\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phone").value("+34 600 000 000"));
        mvc.perform(put("/api/me/phone").with(shipperUser).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"llámame\"}"))
                .andExpect(status().isBadRequest());

        mvc.perform(post("/api/organizations/{orgId}/matches/{matchId}/offers/{id}/accept", carrier, matchId,
                        offerId).with(carrierUser))
                .andExpect(status().isOk());

        String bookingId = jdbc.queryForObject("select id::text from bookings where match_id = ?::uuid",
                String.class, matchId);
        mvc.perform(get("/api/me/notifications").param("unread", "true").with(shipperUser))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].kind").value("offer_accepted"))
                .andExpect(jsonPath("$[0].link").value("/operaciones/" + bookingId));
        verify(email, timeout(5000)).send(eq(shipperEmail), contains("Oferta aceptada"), anyString());

        mvc.perform(get("/api/organizations/{orgId}/matches/{matchId}/conversation", carrier, matchId)
                        .with(carrierUser))
                .andExpect(jsonPath("$.bookingId").value(bookingId))
                .andExpect(jsonPath("$.contacts[0].phone").value("+34 600 000 000"))
                .andExpect(jsonPath("$.contacts[0].role").value("owner"));

        // La recogida avisa al cargador
        mvc.perform(post("/api/organizations/{orgId}/trips/{id}/start", carrier, tripId).with(carrierUser))
                .andExpect(status().isOk());
        mvc.perform(multipart("/api/organizations/{orgId}/bookings/{id}/pickup", carrier, bookingId)
                        .file(new MockMultipartFile("photos", "albaran.jpg", "image/jpeg",
                                OperationApiIntegrationTest.JPEG))
                        .param("lat", "37.8882").param("lon", "-4.7794").with(carrierUser))
                .andExpect(status().isOk());
        mvc.perform(get("/api/me/notifications").with(shipperUser))
                .andExpect(jsonPath("$[0].kind").value("booking_picked_up"))
                .andExpect(jsonPath("$[0].body").value(org.hamcrest.Matchers.containsString("Córdoba → Sevilla")));
        verify(email, timeout(5000)).send(eq(shipperEmail), contains("Mercancía recogida"), anyString());
    }

    @Test
    void incidenciaYCancelacionAvisanALaOtraParte() throws Exception {
        String offerId = JsonPath.read(offer(shipperUser, shipper, 15000).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.id");
        mvc.perform(post("/api/organizations/{orgId}/matches/{matchId}/offers/{id}/accept", carrier, matchId,
                        offerId).with(carrierUser))
                .andExpect(status().isOk());
        String bookingId = jdbc.queryForObject("select id::text from bookings where match_id = ?::uuid",
                String.class, matchId);

        mvc.perform(post("/api/organizations/{orgId}/bookings/{id}/incidents", shipper, bookingId).with(shipperUser)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"kind\":\"delay\",\"description\":\"No llega a la ventana\"}"))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/me/notifications").with(carrierUser))
                .andExpect(jsonPath("$[0].kind").value("incident_opened"))
                .andExpect(jsonPath("$[0].title").value("Incidencia abierta: Retraso"));

        mvc.perform(post("/api/organizations/{orgId}/bookings/{id}/cancel", carrier, bookingId).with(carrierUser)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Avería\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/me/notifications").with(shipperUser))
                .andExpect(jsonPath("$[0].kind").value("booking_cancelled"))
                .andExpect(jsonPath("$[0].body").value(org.hamcrest.Matchers.containsString("Motivo: Avería")));
        // Sin reserva activa, la conversación ya no la muestra
        mvc.perform(get("/api/organizations/{orgId}/matches/{matchId}/conversation", carrier, matchId)
                        .with(carrierUser))
                .andExpect(jsonPath("$.bookingId").doesNotExist());
    }

    @Test
    void bandejaYPreferencias() throws Exception {
        offer(shipperUser, shipper, 15000).andExpect(status().isCreated());
        say(shipperUser, shipper, "Hola").andExpect(status().isCreated());

        mvc.perform(get("/api/me/notifications/unread-count").with(carrierUser))
                .andExpect(jsonPath("$.count").value(2));
        Number id = JsonPath.read(mvc.perform(get("/api/me/notifications").with(carrierUser))
                .andReturn().getResponse().getContentAsString(), "$[0].id");
        mvc.perform(post("/api/me/notifications/{id}/read", id).with(shipperUser)).andExpect(status().isNotFound());
        mvc.perform(post("/api/me/notifications/{id}/read", id).with(carrierUser)).andExpect(status().isNoContent());
        mvc.perform(get("/api/me/notifications/unread-count").with(carrierUser))
                .andExpect(jsonPath("$.count").value(1));
        mvc.perform(post("/api/me/notifications/read-all").with(carrierUser)).andExpect(status().isNoContent());
        mvc.perform(get("/api/me/notifications/unread-count").with(carrierUser))
                .andExpect(jsonPath("$.count").value(0));

        mvc.perform(get("/api/me/notification-settings").with(carrierUser))
                .andExpect(jsonPath("$.emailEnabled").value(true))
                .andExpect(jsonPath("$.pushEnabled").value(true));
        mvc.perform(put("/api/me/notification-settings").with(carrierUser).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"emailEnabled\":false}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/me/notification-settings").with(carrierUser).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"emailEnabled\":false,\"pushEnabled\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emailEnabled").value(false));

        // Sin email: la contraoferta llega a la bandeja pero no al correo
        offer(carrierUser, carrier, 19000).andExpect(status().isCreated());
        offer(shipperUser, shipper, 17000).andExpect(status().isCreated());
        mvc.perform(get("/api/me/notifications").with(carrierUser))
                .andExpect(jsonPath("$[0].title").value(org.hamcrest.Matchers.startsWith("Contraoferta: 170,00")));
        verify(email, after(500).never()).send(eq(carrierEmail), contains("Contraoferta"), anyString());
    }

    @Test
    void dispositivosPush() throws Exception {
        mvc.perform(post("/api/me/push-devices").with(carrierUser).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"abc\",\"platform\":\"symbian\"}"))
                .andExpect(status().isBadRequest());

        String dead = "caducado-" + UUID.randomUUID();
        registerDevice(carrierUser, dead);
        when(push.send(eq(dead), anyString(), anyString(), anyMap())).thenReturn(PushSender.Result.INVALID_TOKEN);
        say(shipperUser, shipper, "¿Seguís ahí?").andExpect(status().isCreated());
        verify(push, timeout(5000)).send(eq(dead), anyString(), anyString(), anyMap());
        // El token que FCM da por caducado se borra
        for (int i = 0; i < 50 && count(dead) > 0; i++) {
            Thread.sleep(100);
        }
        assertThat(count(dead)).isZero();

        String token = "vivo-" + UUID.randomUUID();
        registerDevice(carrierUser, token);
        String body = "{\"token\":\"%s\",\"platform\":\"android\"}".formatted(token);
        mvc.perform(post("/api/me/push-devices/unregister").with(shipperUser).contentType(MediaType.APPLICATION_JSON)
                .content(body)).andExpect(status().isNotFound());
        mvc.perform(post("/api/me/push-devices/unregister").with(carrierUser).contentType(MediaType.APPLICATION_JSON)
                .content(body)).andExpect(status().isNoContent());
        assertThat(count(token)).isZero();
        verify(push, never()).send(eq(token), any(), any(), any());
    }

    private int count(String token) {
        return jdbc.queryForObject("select count(*) from push_devices where token = ?", Integer.class, token);
    }
}
