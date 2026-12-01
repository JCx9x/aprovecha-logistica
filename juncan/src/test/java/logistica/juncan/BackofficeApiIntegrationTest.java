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
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Backoffice del operador: listas (E5-1), coincidencia manual (E5-2) y métricas del piloto (E12-1). */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class BackofficeApiIntegrationTest {

    static final RequestPostProcessor OPERATOR = jwt().jwt(j -> j.claim("cognito:groups", List.of("operators")));

    @Autowired
    MockMvc mvc;

    @MockitoBean
    JwtDecoder jwtDecoder;

    String carrier;
    String shipper;
    String tripId;
    String shipmentId;
    /** Texto único en la dirección de recogida: aísla las métricas de los datos de otros tests. */
    String corridor;

    @BeforeEach
    void datos() throws Exception {
        carrier = TestData.organization(mvc, "carrier");
        tripId = TestData.trip(mvc, carrier,
                TripApiIntegrationTest.viajeAlbaceteCadiz(TestData.vehicle(mvc, carrier, 12)), true);
        shipper = TestData.organization(mvc, "shipper");
        corridor = "Pol-" + UUID.randomUUID().toString().substring(0, 8);
        shipmentId = TestData.shipment(mvc, shipper,
                TestData.shipmentCordobaSevilla().replace("\"address\":\"Córdoba\"",
                        "\"address\":\"Córdoba " + corridor + "\""), true);
    }

    @Test
    void soloElOperadorEntraEnElBackoffice() throws Exception {
        for (String path : List.of("/api/operator/trips", "/api/operator/shipments", "/api/operator/metrics")) {
            mvc.perform(get(path).with(jwt())).andExpect(status().isForbidden());
        }
        mvc.perform(post("/api/operator/matches").with(jwt()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tripId\":\"%s\",\"shipmentId\":\"%s\"}".formatted(tripId, shipmentId)))
                .andExpect(status().isForbidden());
    }

    @Test
    void listasDeViajesYMercanciasConFiltros() throws Exception {
        mvc.perform(get("/api/operator/trips").with(OPERATOR)
                        .param("corridor", "cordoba").param("from", "2026-12-10").param("to", "2026-12-10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '%s')].originAddress".formatted(tripId)).value("Albacete"))
                .andExpect(jsonPath("$[?(@.id == '%s')].stops.length()".formatted(tripId)).value(4))
                .andExpect(jsonPath("$[?(@.id == '%s')].minFreePositions".formatted(tripId)).value(8))
                .andExpect(jsonPath("$[?(@.id == '%s')].orgName".formatted(tripId)).isNotEmpty());
        mvc.perform(get("/api/operator/trips").with(OPERATOR).param("from", "2027-01-01"))
                .andExpect(jsonPath("$[?(@.id == '%s')]".formatted(tripId)).isEmpty());
        mvc.perform(get("/api/operator/trips").with(OPERATOR).param("corridor", "Bilbao"))
                .andExpect(jsonPath("$[?(@.id == '%s')]".formatted(tripId)).isEmpty());

        mvc.perform(get("/api/operator/shipments").with(OPERATOR).param("corridor", corridor))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(shipmentId))
                .andExpect(jsonPath("$[0].status").value("open"))
                .andExpect(jsonPath("$[0].totalPositions").value(5))
                .andExpect(jsonPath("$[0].pickupLocation.lat").value(37.8882));
    }

    @Test
    void elOperadorCasaAManoYLasMetricasLoCuentan() throws Exception {
        mvc.perform(get("/api/operator/metrics").with(OPERATOR).param("corridor", corridor))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shipmentsPublished").value(1))
                .andExpect(jsonPath("$.matches").value(0))
                .andExpect(jsonPath("$.closeRate").doesNotExist());

        String body = mvc.perform(post("/api/operator/matches").with(OPERATOR).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tripId\":\"%s\",\"shipmentId\":\"%s\"}".formatted(tripId, shipmentId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.origin").value("manual"))
                .andExpect(jsonPath("$.status").value("suggested"))
                .andExpect(jsonPath("$.trip.id").value(tripId))
                .andReturn().getResponse().getContentAsString();
        String matchId = JsonPath.read(body, "$.id");
        mvc.perform(post("/api/operator/matches").with(OPERATOR).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tripId\":\"%s\",\"shipmentId\":\"%s\"}".formatted(tripId, shipmentId)))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(post("/api/operator/matches").with(OPERATOR).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tripId\":\"%s\",\"shipmentId\":\"%s\"}".formatted(UUID.randomUUID(), shipmentId)))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/operator/matches").with(OPERATOR).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tripId\":\"%s\"}".formatted(tripId)))
                .andExpect(status().isBadRequest());

        // Las dos partes la ven y negocian como una automática
        mvc.perform(get("/api/organizations/{orgId}/shipments/{id}", shipper, shipmentId).with(jwt()))
                .andExpect(jsonPath("$.status").value("matched"));
        mvc.perform(get("/api/organizations/{orgId}/trips/{id}/matches", carrier, tripId).with(jwt()))
                .andExpect(jsonPath("$[?(@.id == '%s')].origin".formatted(matchId)).value("manual"));
        String offer = mvc.perform(post("/api/organizations/{orgId}/matches/{matchId}/offers", carrier, matchId)
                        .with(jwt()).contentType(MediaType.APPLICATION_JSON).content("{\"amountCents\":19000}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        mvc.perform(post("/api/organizations/{orgId}/matches/{matchId}/offers/{id}/accept", shipper, matchId,
                JsonPath.read(offer, "$.id")).with(jwt())).andExpect(status().isOk());

        mvc.perform(get("/api/operator/metrics").with(OPERATOR).param("corridor", corridor))
                .andExpect(jsonPath("$.tripsPublished").value(1)) // la parada de recogida entra en el viaje
                .andExpect(jsonPath("$.shipmentsPublished").value(1))
                .andExpect(jsonPath("$.matches").value(1))
                .andExpect(jsonPath("$.manualMatches").value(1))
                .andExpect(jsonPath("$.bookings").value(1))
                .andExpect(jsonPath("$.closeRate").value(1.0))
                .andExpect(jsonPath("$.avgPriceCents").value(19000))
                .andExpect(jsonPath("$.avgPricePerPalletCents").value(3800))
                .andExpect(jsonPath("$.avgHoursToMatch").isNumber())
                .andExpect(jsonPath("$.openIncidents").value(0));
        mvc.perform(get("/api/operator/metrics").with(OPERATOR).param("from", "2026-12-31").param("to", "2026-12-01"))
                .andExpect(status().isUnprocessableContent());
    }
}
