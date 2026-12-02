package logistica.juncan;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.UUID;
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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Aceptación expresa de las condiciones legales: sin aceptar la versión vigente, la API responde
 * {@code 428}; una versión nueva obliga a aceptarla otra vez. Los demás tests desactivan la
 * exigencia (src/test/resources/config/application.properties); este la vuelve a activar.
 *
 * <p>Las versiones que publica el operador quedan en la base de datos compartida, así que cada test
 * usa una persona nueva y lee las versiones vigentes en lugar de suponerlas.
 */
@SpringBootTest(properties = "juncan.legal.require-acceptance=true")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class LegalApiIntegrationTest {

    static final RequestPostProcessor OPERATOR = jwt()
            .jwt(j -> j.subject("legal-operador").claim("cognito:groups", List.of("operators")));

    @Autowired
    MockMvc mvc;

    @MockitoBean
    JwtDecoder jwtDecoder;

    private static JwtRequestPostProcessor newUser() {
        String sub = "legal-" + UUID.randomUUID();
        return jwt().jwt(j -> j.subject(sub).claim("email", sub + "@example.com").claim("name", "Lucía Pérez"));
    }

    private String legalStatus(RequestPostProcessor user) throws Exception {
        return mvc.perform(get("/api/legal/status").with(user)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private ResultActions accept(RequestPostProcessor user, List<String> ids) throws Exception {
        String body = "{\"documentIds\":[" + String.join(",", ids.stream().map(id -> "\"" + id + "\"").toList()) + "]}";
        return mvc.perform(post("/api/legal/acceptances").with(user).contentType(MediaType.APPLICATION_JSON)
                .content(body).header("User-Agent", "JunCan test"));
    }

    private ResultActions publish(RequestPostProcessor user, String kind, String version) throws Exception {
        return mvc.perform(post("/api/operator/legal/documents").with(user).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"kind":"%s","version":"%s","title":"Condiciones generales de uso",
                         "body":"Primer párrafo.\\n\\nSegundo párrafo."}""".formatted(kind, version)));
    }

    @Test
    void sinAceptarLasCondicionesLaApiResponde428() throws Exception {
        var user = newUser();
        mvc.perform(get("/api/organizations").with(user))
                .andExpect(status().isPreconditionRequired())
                .andExpect(jsonPath("$.code").value("legal_acceptance_required"))
                .andExpect(jsonPath("$.detail").value(containsString("condiciones")));
        // Leer quién es y las condiciones sí se puede
        mvc.perform(get("/api/me").with(user)).andExpect(status().isOk());
        mvc.perform(get("/api/legal/status").with(user))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pending").value(true))
                .andExpect(jsonPath("$.documents.length()").value(2))
                .andExpect(jsonPath("$.documents[0].kind").value("terms"))
                .andExpect(jsonPath("$.documents[1].kind").value("privacy"))
                .andExpect(jsonPath("$.documents[0].body").isString())
                .andExpect(jsonPath("$.documents[0].acceptedAt").value(nullValue()));
    }

    @Test
    void hayQueAceptarCadaDocumentoParaSeguir() throws Exception {
        var user = newUser();
        String body = legalStatus(user);
        String terms = JsonPath.read(body, "$.documents[0].id");
        String privacy = JsonPath.read(body, "$.documents[1].id");

        accept(user, List.of(terms))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pending").value(true))
                .andExpect(jsonPath("$.documents[0].acceptedAt").isString())
                .andExpect(jsonPath("$.documents[1].acceptedAt").value(nullValue()));
        mvc.perform(get("/api/organizations").with(user)).andExpect(status().isPreconditionRequired());

        accept(user, List.of(terms, privacy))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pending").value(false));
        mvc.perform(get("/api/organizations").with(user)).andExpect(status().isOk());

        // Validación y documentos que no son la versión vigente
        accept(user, List.of()).andExpect(status().isBadRequest());
        accept(user, List.of(UUID.randomUUID().toString())).andExpect(status().isUnprocessableContent());
    }

    @Test
    void unaVersionNuevaObligaAAceptarOtraVez() throws Exception {
        var user = newUser();
        String before = legalStatus(user);
        String oldTerms = JsonPath.read(before, "$.documents[0].id");
        String privacy = JsonPath.read(before, "$.documents[1].id");
        accept(user, List.of(oldTerms, privacy)).andExpect(jsonPath("$.pending").value(false));

        String version = "test-" + UUID.randomUUID();
        String created = publish(OPERATOR, "terms", version)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.version").value(version))
                .andExpect(jsonPath("$.current").value(true))
                .andReturn().getResponse().getContentAsString();
        String newTerms = JsonPath.read(created, "$.id");

        mvc.perform(get("/api/organizations").with(user)).andExpect(status().isPreconditionRequired());
        mvc.perform(get("/api/legal/status").with(user))
                .andExpect(jsonPath("$.pending").value(true))
                .andExpect(jsonPath("$.documents[0].id").value(newTerms))
                .andExpect(jsonPath("$.documents[0].acceptedAt").value(nullValue()))
                .andExpect(jsonPath("$.documents[1].acceptedAt").isString());

        // La versión anterior ya no vale
        accept(user, List.of(oldTerms)).andExpect(status().isUnprocessableContent());
        accept(user, List.of(newTerms)).andExpect(jsonPath("$.pending").value(false));
        mvc.perform(get("/api/organizations").with(user)).andExpect(status().isOk());

        mvc.perform(get("/api/operator/legal/documents").with(OPERATOR))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + newTerms + "' && @.current == true && @.acceptances == 1)]")
                        .isNotEmpty())
                .andExpect(jsonPath("$[?(@.id == '" + oldTerms + "' && @.current == false)]").isNotEmpty());
    }

    @Test
    void soloElOperadorPublicaVersionesYNoSeRepiten() throws Exception {
        var user = newUser();
        String current = legalStatus(user);
        accept(user, List.of(JsonPath.<String>read(current, "$.documents[0].id"),
                JsonPath.<String>read(current, "$.documents[1].id"))).andExpect(status().isOk());
        publish(user, "terms", "x-" + UUID.randomUUID()).andExpect(status().isForbidden());
        mvc.perform(get("/api/operator/legal/documents").with(user)).andExpect(status().isForbidden());

        String version = "test-" + UUID.randomUUID();
        publish(OPERATOR, "privacy", version).andExpect(status().isCreated());
        publish(OPERATOR, "privacy", version)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(containsString(version)));
        publish(OPERATOR, "cookies", "v1").andExpect(status().isBadRequest());

        // El operador no tiene que aceptar para usar el backoffice
        mvc.perform(get("/api/organizations").with(OPERATOR)).andExpect(status().isOk());
    }
}
