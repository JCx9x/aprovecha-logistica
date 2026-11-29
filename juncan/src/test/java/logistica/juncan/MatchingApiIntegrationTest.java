package logistica.juncan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Matching automático: prefiltro PostGIS, tramos afectados y capacidad (E7-1, E7-2). La BD es
 * compartida con otros tests, así que se comprueba siempre la coincidencia con el viaje propio.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class MatchingApiIntegrationTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    JwtDecoder jwtDecoder;

    String carrier;
    String tripId;
    String shipper;

    @BeforeEach
    void viajePublicadoYCargador() throws Exception {
        carrier = TestData.organization(mvc, "carrier");
        String vehicle = TestData.vehicle(mvc, carrier, 12);
        // 12 / 8 / 12 posiciones libres en Albacete → Córdoba → Sevilla → Cádiz
        tripId = TestData.trip(mvc, carrier, TripApiIntegrationTest.viajeAlbaceteCadiz(vehicle), true);
        shipper = TestData.organization(mvc, "shipper");
    }

    private List<Map<String, Object>> search(String shipmentId) throws Exception {
        String body = mvc.perform(post("/api/organizations/{orgId}/shipments/{id}/matches/search", shipper,
                        shipmentId).with(jwt()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$[?(@.trip.id == '" + tripId + "')]");
    }

    @Test
    void encuentraViajeConHuecoEnElTramo() throws Exception {
        // 5 posiciones de Córdoba a Sevilla: caben en el tramo con 8 libres
        String shipmentId = TestData.shipment(mvc, shipper, TestData.shipmentCordobaSevilla(), true);

        List<Map<String, Object>> mine = search(shipmentId);
        assertThat(mine).hasSize(1);
        Map<String, Object> match = mine.getFirst();
        assertThat(match).containsEntry("origin", "auto").containsEntry("status", "suggested")
                .containsEntry("fromLegIdx", 1).containsEntry("toLegIdx", 1);
        assertThat((Integer) match.get("detourM")).isLessThan(1000);
        assertThat(((Number) match.get("score")).doubleValue()).isGreaterThan(95);
        assertThat(match.get("createdAt")).isNotNull();
        assertThat(JsonPath.<String>read(match, "$.trip.originAddress")).isEqualTo("Albacete");

        // Repetir la búsqueda no duplica la coincidencia
        assertThat(search(shipmentId)).hasSize(1);

        mvc.perform(get("/api/organizations/{orgId}/shipments/{id}", shipper, shipmentId).with(jwt()))
                .andExpect(jsonPath("$.status").value("matched"));
        mvc.perform(get("/api/organizations/{orgId}/shipments/{id}/matches", shipper, shipmentId).with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.trip.id == '" + tripId + "')]").exists());

        String matchId = (String) match.get("id");
        assertThat(JsonPath.<Double>read(match, "$.shipment.pickupLocation.lat")).isEqualTo(37.8882);
        assertThat(JsonPath.<Double>read(match, "$.shipment.dropoffLocation.lon")).isEqualTo(-5.9845);

        // Detalle y listado de la empresa, para cada parte; un tercero no la ve
        mvc.perform(get("/api/organizations/{orgId}/matches/{id}", carrier, matchId).with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trip.id").value(tripId));
        mvc.perform(get("/api/organizations/{orgId}/matches/{id}", shipper, matchId).with(jwt()))
                .andExpect(status().isOk());
        String other = TestData.organization(mvc, "carrier");
        mvc.perform(get("/api/organizations/{orgId}/matches/{id}", other, matchId).with(jwt()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/organizations/{orgId}/matches", carrier).with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(matchId));
        // El cargador puede tener coincidencias con viajes de otros tests (BD compartida)
        mvc.perform(get("/api/organizations/{orgId}/matches", shipper).param("status", "suggested").with(jwt()))
                .andExpect(jsonPath("$[?(@.id == '" + matchId + "')]").exists());
        mvc.perform(get("/api/organizations/{orgId}/matches", shipper).param("status", "accepted").with(jwt()))
                .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/organizations/{orgId}/matches", other).with(jwt()))
                .andExpect(jsonPath("$.length()").value(0));

        // El transportista la ve desde su viaje, con los datos de la mercancía
        mvc.perform(get("/api/organizations/{orgId}/trips/{id}/matches", carrier, tripId).with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].shipment.id").value(shipmentId))
                .andExpect(jsonPath("$[0].shipment.totalPositions").value(5))
                .andExpect(jsonPath("$[0].shipment.pickupAddress").value("Córdoba"));
    }

    @Test
    void recorridoCompletoUsaTodosLosTramos() throws Exception {
        String json = TestData.shipmentCordobaSevilla()
                .replace("\"lat\":37.8882,\"lon\":-4.7794},\"address\":\"Córdoba\"",
                        "\"lat\":38.9943,\"lon\":-1.8585},\"address\":\"Albacete\"")
                .replace("\"lat\":37.3891,\"lon\":-5.9845},\"address\":\"Sevilla\"",
                        "\"lat\":36.5271,\"lon\":-6.2886},\"address\":\"Cádiz\"");
        String shipmentId = TestData.shipment(mvc, shipper, json, true);
        List<Map<String, Object>> mine = search(shipmentId);
        assertThat(mine).hasSize(1);
        assertThat(mine.getFirst()).containsEntry("fromLegIdx", 0).containsEntry("toLegIdx", 2);
    }

    @Test
    void descartaSiNoCabeEnElTramo() throws Exception {
        // 8 europalés + 1 americano = 10 posiciones; el tramo Córdoba → Sevilla solo tiene 8
        String shipmentId = TestData.shipment(mvc, shipper,
                TestData.shipmentCordobaSevilla().replace("\"quantity\":3", "\"quantity\":8"), true);
        assertThat(search(shipmentId)).isEmpty();
    }

    @Test
    void descartaSentidoContrario() throws Exception {
        String json = TestData.shipmentCordobaSevilla()
                .replace("\"lat\":37.8882,\"lon\":-4.7794}", "\"lat\":0,\"lon\":0}")
                .replace("\"lat\":37.3891,\"lon\":-5.9845}", "\"lat\":37.8882,\"lon\":-4.7794}")
                .replace("\"lat\":0,\"lon\":0}", "\"lat\":37.3891,\"lon\":-5.9845}");
        String shipmentId = TestData.shipment(mvc, shipper, json, true);
        assertThat(search(shipmentId)).isEmpty();
    }

    @Test
    void ignoraViajesEnBorrador() throws Exception {
        String vehicle = TestData.vehicle(mvc, carrier, 33);
        String draftTrip = TestData.trip(mvc, carrier, TripApiIntegrationTest.viajeAlbaceteCadiz(vehicle), false);
        String shipmentId = TestData.shipment(mvc, shipper, TestData.shipmentCordobaSevilla(), true);
        String body = mvc.perform(post("/api/organizations/{orgId}/shipments/{id}/matches/search", shipper,
                        shipmentId).with(jwt()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<Object>>read(body, "$[?(@.trip.id == '" + draftTrip + "')]")).isEmpty();
    }

    @Test
    void mercanciaSinPublicarDa422() throws Exception {
        String shipmentId = TestData.shipment(mvc, shipper, TestData.shipmentCordobaSevilla(), false);
        mvc.perform(post("/api/organizations/{orgId}/shipments/{id}/matches/search", shipper, shipmentId)
                        .with(jwt()))
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void noEncontradoYValidacion() throws Exception {
        String shipmentId = TestData.shipment(mvc, shipper, TestData.shipmentCordobaSevilla(), true);
        // Otra empresa no puede buscar ni ver las coincidencias de esta mercancía o de este viaje
        mvc.perform(post("/api/organizations/{orgId}/shipments/{id}/matches/search", carrier, shipmentId)
                        .with(jwt()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/organizations/{orgId}/trips/{id}/matches", shipper, tripId).with(jwt()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/organizations/{orgId}/shipments/{id}/matches", shipper, UUID.randomUUID())
                        .with(jwt()))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/organizations/{orgId}/shipments/{id}/matches/search", shipper, shipmentId)
                        .param("radiusKm", "500").with(jwt()))
                .andExpect(status().isBadRequest());
    }
}
