package logistica.juncan;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Ofertas y contraofertas sobre una coincidencia (E8-2). */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class OfferApiIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @MockitoBean
    JwtDecoder jwtDecoder;

    String carrier;
    String shipper;
    String tripId;
    String shipmentId;
    String matchId;

    @BeforeEach
    void coincidencia() throws Exception {
        carrier = TestData.organization(mvc, "carrier");
        String vehicle = TestData.vehicle(mvc, carrier, 12);
        tripId = TestData.trip(mvc, carrier, TripApiIntegrationTest.viajeAlbaceteCadiz(vehicle), true);
        shipper = TestData.organization(mvc, "shipper");
        shipmentId = TestData.shipment(mvc, shipper, TestData.shipmentCordobaSevilla(), true);
        String body = mvc.perform(post("/api/organizations/{orgId}/shipments/{id}/matches/search", shipper,
                        shipmentId).with(jwt()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<String> ids = JsonPath.read(body, "$[?(@.trip.id == '" + tripId + "')].id");
        matchId = ids.getFirst();
    }

    private ResultActions offer(String orgId, int cents) throws Exception {
        return mvc.perform(post("/api/organizations/{orgId}/matches/{matchId}/offers", orgId, matchId).with(jwt())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"amountCents\":%d,\"conditions\":\"Descarga con transpaleta\"}".formatted(cents)));
    }

    private String id(ResultActions result) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id");
    }

    private ResultActions action(String orgId, String offerId, String action) throws Exception {
        return mvc.perform(post("/api/organizations/{orgId}/matches/{matchId}/offers/{id}/" + action, orgId,
                matchId, offerId).with(jwt()));
    }

    @Test
    void negociaHastaAceptar() throws Exception {
        String first = id(offer(shipper, 15000)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("pending"))
                .andExpect(jsonPath("$.madeByMe").value(true))
                .andExpect(jsonPath("$.amountCents").value(15000))
                .andExpect(jsonPath("$.expiresAt").exists())
                .andExpect(jsonPath("$.createdAt").exists()));

        // La coincidencia pasa a negociación
        mvc.perform(get("/api/organizations/{orgId}/trips/{id}/matches", carrier, tripId).with(jwt()))
                .andExpect(jsonPath("$[0].status").value("negotiating"));

        // El cargador no puede hacer otra mientras la suya está pendiente
        offer(shipper, 16000).andExpect(status().isUnprocessableContent());

        // Contraoferta del transportista: la primera queda 'countered'
        String counter = id(offer(carrier, 19000).andExpect(status().isCreated()));

        mvc.perform(get("/api/organizations/{orgId}/matches/{matchId}/offers", shipper, matchId).with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(first))
                .andExpect(jsonPath("$[0].status").value("countered"))
                .andExpect(jsonPath("$[1].status").value("pending"))
                .andExpect(jsonPath("$[1].madeByMe").value(false));

        // Nadie acepta su propia oferta, y la ya contraofertada no se puede aceptar
        action(carrier, counter, "accept").andExpect(status().isUnprocessableContent());
        action(carrier, first, "accept").andExpect(status().isUnprocessableContent());

        action(shipper, counter, "accept")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("accepted"));

        mvc.perform(get("/api/organizations/{orgId}/shipments/{id}/matches", shipper, shipmentId).with(jwt()))
                .andExpect(jsonPath("$[?(@.id == '" + matchId + "')].status").value("accepted"));

        // Coincidencia cerrada: no hay más ofertas
        offer(shipper, 20000).andExpect(status().isUnprocessableContent());
    }

    @Test
    void rechazarYRetirar() throws Exception {
        String first = id(offer(carrier, 21000).andExpect(status().isCreated()));
        action(carrier, first, "reject").andExpect(status().isUnprocessableContent());
        action(shipper, first, "reject").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("rejected"));

        String second = id(offer(carrier, 20000).andExpect(status().isCreated()));
        action(shipper, second, "withdraw").andExpect(status().isUnprocessableContent());
        action(carrier, second, "withdraw").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("withdrawn"));

        // Tras retirarla puede volver a ofertar
        offer(carrier, 19500).andExpect(status().isCreated());
    }

    @Test
    void ofertaCaducadaNoSePuedeAceptar() throws Exception {
        String offerId = id(offer(carrier, 18000).andExpect(status().isCreated()));
        jdbc.update("update offers set expires_at = now() - interval '1 minute' where id = ?::uuid", offerId);

        action(shipper, offerId, "accept").andExpect(status().isUnprocessableContent());
        mvc.perform(get("/api/organizations/{orgId}/matches/{matchId}/offers", carrier, matchId).with(jwt()))
                .andExpect(jsonPath("$[0].status").value("expired"));
        // Caducada, ya no bloquea una nueva oferta del mismo transportista
        offer(carrier, 17500).andExpect(status().isCreated());
    }

    @Test
    void terceroNoVeLaNegociacion() throws Exception {
        String other = TestData.organization(mvc, "carrier");
        offer(other, 15000).andExpect(status().isNotFound());
        mvc.perform(get("/api/organizations/{orgId}/matches/{matchId}/offers", other, matchId).with(jwt()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/organizations/{orgId}/matches/{matchId}/offers", shipper, UUID.randomUUID())
                        .with(jwt()))
                .andExpect(status().isNotFound());
        action(carrier, UUID.randomUUID().toString(), "accept").andExpect(status().isNotFound());
    }

    @Test
    void mercanciaCanceladaCierraLaNegociacion() throws Exception {
        mvc.perform(post("/api/organizations/{orgId}/shipments/{id}/cancel", shipper, shipmentId).with(jwt()))
                .andExpect(status().isOk());
        offer(carrier, 15000).andExpect(status().isUnprocessableContent());
    }

    @Test
    void validaPeticion() throws Exception {
        offer(shipper, 0).andExpect(status().isBadRequest());
        mvc.perform(post("/api/organizations/{orgId}/matches/{matchId}/offers", shipper, matchId).with(jwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amountCents\":15000,\"expiresInHours\":500}"))
                .andExpect(status().isBadRequest());
    }
}
