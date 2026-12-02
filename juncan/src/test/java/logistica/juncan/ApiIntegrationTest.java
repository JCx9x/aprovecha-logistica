package logistica.juncan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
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

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ApiIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    /** No hay Cognito en los tests: los JWT se simulan con {@code jwt()}. */
    @MockitoBean
    JwtDecoder jwtDecoder;

    @Test
    void migracionCreaEsquemaConPostgis() {
        Integer tablas = jdbc.queryForObject("""
                select count(*) from information_schema.tables
                where table_schema = 'public' and table_type = 'BASE TABLE'
                  and table_name not in ('spatial_ref_sys', 'flyway_schema_history')
                  and table_name not like 'location_pings_%'
                """, Integer.class);
        // 27 del esquema inicial + stripe_accounts y stripe_webhook_events (V5)
        // + driver_invitations (V6) + platform_settings (V8) + push_devices y notification_settings (V9)
        // + legal_documents y legal_acceptances (V12)
        assertThat(tablas).isEqualTo(35);
        assertThat(jdbc.queryForObject("select postgis_version()", String.class)).isNotBlank();
    }

    @Test
    void healthEsPublico() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }

    @Test
    void apiExigeToken() throws Exception {
        mvc.perform(get("/api/organizations")).andExpect(status().isUnauthorized());
    }

    @Test
    void creaEmpresaYVehiculo() throws Exception {
        String taxId = "B" + UUID.randomUUID().toString().substring(0, 8);
        String body = mvc.perform(post("/api/organizations").with(jwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"kind":"carrier","legalName":"Transportes Prueba SL","taxId":"%s"}
                                """.formatted(taxId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.kind").value("carrier"))
                .andExpect(jsonPath("$.verification").value("pending"))
                .andExpect(jsonPath("$.countryCode").value("ES"))
                .andExpect(jsonPath("$.createdAt").exists())
                .andReturn().getResponse().getContentAsString();
        String orgId = JsonPath.read(body, "$.id");

        mvc.perform(post("/api/organizations/{id}/vehicles", orgId).with(jwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"plate":"1234 abc","payloadKg":24000,"volumeM3":90.00}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.plate").value("1234 ABC"))
                .andExpect(jsonPath("$.type").value("curtainsider"))
                .andExpect(jsonPath("$.palletPositions").value(33));

        mvc.perform(get("/api/organizations/{id}/vehicles", orgId).with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        // CIF duplicado -> 409
        mvc.perform(post("/api/organizations").with(jwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"kind":"shipper","legalName":"Otra SL","taxId":"%s"}
                                """.formatted(taxId)))
                .andExpect(status().isConflict());
    }

    @Test
    void vehiculosDeEmpresaInexistenteDa404() throws Exception {
        mvc.perform(get("/api/organizations/{id}/vehicles", UUID.randomUUID()).with(jwt()))
                .andExpect(status().isNotFound());
    }

    @Test
    void validaPeticion() throws Exception {
        mvc.perform(post("/api/organizations").with(jwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"kind\":\"carrier\"}"))
                .andExpect(status().isBadRequest());
    }
}
