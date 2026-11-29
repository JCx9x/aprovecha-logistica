package logistica.juncan;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Permisos por empresa con la seguridad activa (E2-1). */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AuthorizationIntegrationTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    JwtDecoder jwtDecoder;

    JwtRequestPostProcessor ana;
    JwtRequestPostProcessor luis;
    String orgId;

    static JwtRequestPostProcessor user(String name) {
        String sub = name + "-" + UUID.randomUUID();
        return jwt().jwt(j -> j.subject(sub).claim("email", sub + "@example.com").claim("name", name));
    }

    @BeforeEach
    void empresaDeAna() throws Exception {
        ana = user("Ana");
        luis = user("Luis");
        orgId = TestData.organization(mvc, ana, "carrier");
    }

    @Test
    void soloLosMiembrosAccedenALaEmpresa() throws Exception {
        mvc.perform(get("/api/organizations/{id}", orgId).with(ana)).andExpect(status().isOk());
        mvc.perform(get("/api/organizations/{id}/trips", orgId).with(ana)).andExpect(status().isOk());

        mvc.perform(get("/api/organizations/{id}", orgId).with(luis))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("No perteneces a esta empresa"));
        mvc.perform(get("/api/organizations/{id}/trips", orgId).with(luis)).andExpect(status().isForbidden());
        mvc.perform(post("/api/organizations/{id}/vehicles", orgId).with(luis)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"plate\":\"9999 ZZZ\",\"payloadKg\":24000,\"volumeM3\":90}"))
                .andExpect(status().isForbidden());
        // Empresa inexistente: 404, no 403
        mvc.perform(get("/api/organizations/{id}/trips", UUID.randomUUID()).with(luis))
                .andExpect(status().isNotFound());
    }

    @Test
    void listadoSoloConLasEmpresasPropias() throws Exception {
        mvc.perform(get("/api/organizations").with(ana))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(orgId));
        mvc.perform(get("/api/organizations").with(luis))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void operadorVeTodasLasEmpresas() throws Exception {
        JwtRequestPostProcessor operator = jwt().jwt(j -> j.subject("op-" + UUID.randomUUID())
                .claim("cognito:groups", List.of("operators")));
        mvc.perform(get("/api/organizations/{id}/trips", orgId).with(operator)).andExpect(status().isOk());
        mvc.perform(get("/api/organizations").with(operator))
                .andExpect(jsonPath("$[?(@.id == '" + orgId + "')]").exists());
    }

    @Test
    void operadorConGruposDeKeycloak() throws Exception {
        JwtRequestPostProcessor operator = jwt().jwt(j -> j.subject("kc-op-" + UUID.randomUUID())
                .claim("groups", List.of("operators")));
        mvc.perform(get("/api/organizations/{id}/trips", orgId).with(operator)).andExpect(status().isOk());
        JwtRequestPostProcessor other = jwt().jwt(j -> j.subject("kc-" + UUID.randomUUID())
                .claim("groups", List.of("otros")));
        mvc.perform(get("/api/organizations/{id}/trips", orgId).with(other)).andExpect(status().isForbidden());
    }

    @Test
    void elTokenActualizaEmailYNombre() throws Exception {
        String sub = "sin-email-" + UUID.randomUUID();
        mvc.perform(get("/api/me").with(jwt().jwt(j -> j.subject(sub))))
                .andExpect(jsonPath("$.email").value(sub + "@sin-email.invalid"));
        mvc.perform(get("/api/me").with(jwt().jwt(j -> j.subject(sub).claim("email", "eva@example.com")
                        .claim("name", "Eva López"))))
                .andExpect(jsonPath("$.email").value("eva@example.com"))
                .andExpect(jsonPath("$.fullName").value("Eva López"));
    }
}
