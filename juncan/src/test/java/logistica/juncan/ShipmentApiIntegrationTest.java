package logistica.juncan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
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

/** Mercancías con líneas, totales y ventanas horarias (E4-1, E4-2). */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ShipmentApiIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @MockitoBean
    JwtDecoder jwtDecoder;

    String orgId;

    @BeforeEach
    void cargador() throws Exception {
        orgId = TestData.organization(mvc, "shipper");
    }

    @Test
    void creaMercanciaConTotales() throws Exception {
        String sub = "cognito-" + UUID.randomUUID();
        String body = mvc.perform(post("/api/organizations/{orgId}/shipments", orgId)
                        .with(jwt().jwt(j -> j.subject(sub).claim("email", sub + "@example.com").claim("name", "Ana")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TestData.shipmentCordobaSevilla()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("draft"))
                .andExpect(jsonPath("$.category").value("general_palletised"))
                .andExpect(jsonPath("$.pickup.address").value("Córdoba"))
                .andExpect(jsonPath("$.pickup.location.lat").value(37.8882))
                .andExpect(jsonPath("$.pickup.from").value("2026-12-10T08:00:00Z"))
                .andExpect(jsonPath("$.dropoff.to").value("2026-12-10T20:00:00Z"))
                // 3 europalés (3 posiciones) + 1 americano (1,25 -> 2 posiciones)
                .andExpect(jsonPath("$.totalPositions").value(5))
                .andExpect(jsonPath("$.totalWeightKg").value(2500))
                // 3 × 1,2 × 0,8 × 1,5 + 1,2 × 1,0 × 1,2 = 4,32 + 1,44
                .andExpect(jsonPath("$.totalVolumeM3").value(5.76))
                .andExpect(jsonPath("$.targetPriceCents").value(18000))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[1].widthMm").value(1000))
                .andExpect(jsonPath("$.warnings.length()").value(0))
                .andExpect(jsonPath("$.createdAt").exists())
                .andReturn().getResponse().getContentAsString();
        String shipmentId = JsonPath.read(body, "$.id");
        String createdBy = JsonPath.read(body, "$.createdBy");

        // El usuario del token se da de alta en users
        assertThat(jdbc.queryForObject("select cognito_sub from users where id = ?::uuid", String.class, createdBy))
                .isEqualTo(sub);

        mvc.perform(post("/api/organizations/{orgId}/shipments/{id}/publish", orgId, shipmentId).with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("open"))
                .andExpect(jsonPath("$.pickup.to").value("2026-12-10T12:00:00Z"));

        mvc.perform(get("/api/organizations/{orgId}/shipments", orgId).param("status", "open").with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].totalPositions").value(5));

        mvc.perform(get("/api/organizations/{orgId}/shipments/{id}", orgId, shipmentId).with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2));

        mvc.perform(post("/api/organizations/{orgId}/shipments/{id}/cancel", orgId, shipmentId).with(jwt()))
                .andExpect(jsonPath("$.status").value("cancelled"));
        mvc.perform(post("/api/organizations/{orgId}/shipments/{id}/publish", orgId, shipmentId).with(jwt()))
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void avisaSiNoCabeEnUnTrailer() throws Exception {
        mvc.perform(post("/api/organizations/{orgId}/shipments", orgId).with(jwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TestData.shipmentCordobaSevilla().replace("\"quantity\":3", "\"quantity\":40")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalPositions").value(42))
                .andExpect(jsonPath("$.warnings.length()").value(1));
    }

    @Test
    void rechazaVentanasIncoherentes() throws Exception {
        // Recogida que termina antes de empezar
        mvc.perform(post("/api/organizations/{orgId}/shipments", orgId).with(jwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TestData.shipmentCordobaSevilla().replace("2026-12-10T12:00:00Z", "2026-12-10T07:00:00Z")))
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void transportistaNoPublicaMercancia() throws Exception {
        String carrier = TestData.organization(mvc, "carrier");
        mvc.perform(post("/api/organizations/{orgId}/shipments", carrier).with(jwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TestData.shipmentCordobaSevilla()))
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void bultoSinMedidasDa422() throws Exception {
        mvc.perform(post("/api/organizations/{orgId}/shipments", orgId).with(jwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TestData.shipmentCordobaSevilla().replace("\"pallet\":\"american\"", "\"pallet\":\"other\"")))
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void noEncontradoYValidacion() throws Exception {
        String other = TestData.organization(mvc, "shipper");
        String body = mvc.perform(post("/api/organizations/{orgId}/shipments", orgId).with(jwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TestData.shipmentCordobaSevilla()))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String shipmentId = JsonPath.read(body, "$.id");

        mvc.perform(get("/api/organizations/{orgId}/shipments/{id}", other, shipmentId).with(jwt()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/organizations/{orgId}/shipments", UUID.randomUUID()).with(jwt()))
                .andExpect(status().isNotFound());

        // Sin líneas
        mvc.perform(post("/api/organizations/{orgId}/shipments", orgId).with(jwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TestData.shipmentCordobaSevilla().replaceAll("(?s)\"items\":\\[.*?\\}\\],", "\"items\":[],")))
                .andExpect(status().isBadRequest());
        // Sin ventana de recogida
        mvc.perform(post("/api/organizations/{orgId}/shipments", orgId).with(jwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TestData.shipmentCordobaSevilla().replace("\"from\":\"2026-12-10T08:00:00Z\",", "")))
                .andExpect(status().isBadRequest());
    }
}
