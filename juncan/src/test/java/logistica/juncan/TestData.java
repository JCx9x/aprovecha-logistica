package logistica.juncan;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/** Altas comunes para los tests de integración, con datos únicos (la BD es compartida). */
final class TestData {

    private TestData() {
    }

    static String organization(MockMvc mvc, String kind) throws Exception {
        String taxId = "B" + UUID.randomUUID().toString().substring(0, 8);
        String body = mvc.perform(post("/api/organizations").with(jwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"kind":"%s","legalName":"Empresa %s SL","taxId":"%s"}
                                """.formatted(kind, taxId, taxId)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    static String vehicle(MockMvc mvc, String orgId, int palletPositions) throws Exception {
        String plate = UUID.randomUUID().toString().substring(0, 7);
        String body = mvc.perform(post("/api/organizations/{id}/vehicles", orgId).with(jwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"plate":"%s","payloadKg":24000,"volumeM3":90.00,"palletPositions":%d}
                                """.formatted(plate, palletPositions)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }
}
