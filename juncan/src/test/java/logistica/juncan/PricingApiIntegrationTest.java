package logistica.juncan;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.UUID;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Precio recomendado de una coincidencia (E8-1). */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class PricingApiIntegrationTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    JwtDecoder jwtDecoder;

    String carrier;
    String shipper;
    String matchId;

    @BeforeEach
    void coincidencia() throws Exception {
        carrier = TestData.organization(mvc, "carrier");
        String tripId = TestData.trip(mvc, carrier,
                TripApiIntegrationTest.viajeAlbaceteCadiz(TestData.vehicle(mvc, carrier, 12)), true);
        shipper = TestData.organization(mvc, "shipper");
        String shipmentId = TestData.shipment(mvc, shipper, TestData.shipmentCordobaSevilla(), true);
        String body = mvc.perform(post("/api/organizations/{orgId}/shipments/{id}/matches/search", shipper,
                        shipmentId).with(jwt()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        matchId = JsonPath.<List<String>>read(body, "$[?(@.trip.id == '" + tripId + "')].id").getFirst();
    }

    @Test
    void lasDosPartesVenElMismoPrecioConSuExplicacion() throws Exception {
        String path = "/api/organizations/{orgId}/matches/{matchId}/price-estimate";
        String body = mvc.perform(get(path, shipper, matchId).with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.matchId").value(matchId))
                .andExpect(jsonPath("$.formulaVersion").value("coste-v1"))
                .andExpect(jsonPath("$.recommendedCents").value(Matchers.greaterThanOrEqualTo(5000)))
                .andExpect(jsonPath("$.estimated").value(true))
                .andExpect(jsonPath("$.tollsCents").doesNotExist())
                .andExpect(jsonPath("$.handlingCents").value(3000))
                .andExpect(jsonPath("$.spaceShare").value(0.4167)) // 5 de 12 posiciones
                .andExpect(jsonPath("$.lines.length()").value(5))
                .andExpect(jsonPath("$.lines[0].concept").value("Espacio"))
                .andExpect(jsonPath("$.lines[2].concept").value("Peajes"))
                .andExpect(jsonPath("$.createdAt").exists())
                .andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(body, "$.id");

        // El transportista ve el mismo cálculo: no se repite mientras no cambie la fórmula
        mvc.perform(get(path, carrier, matchId).with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id));

        mvc.perform(get(path, TestData.organization(mvc, "shipper"), matchId).with(jwt()))
                .andExpect(status().isNotFound());
        mvc.perform(get(path, shipper, UUID.randomUUID()).with(jwt()))
                .andExpect(status().isNotFound());
    }
}
