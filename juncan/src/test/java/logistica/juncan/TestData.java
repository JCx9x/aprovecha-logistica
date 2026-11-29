package logistica.juncan;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Altas comunes para los tests de integración, con datos únicos (la BD es compartida). Sin
 * {@code auth}, las peticiones van con {@code jwt()} (usuario {@code user}), que queda como
 * propietario de las empresas que crea.
 */
final class TestData {

    private TestData() {
    }

    static String organization(MockMvc mvc, String kind) throws Exception {
        return organization(mvc, jwt(), kind);
    }

    static String organization(MockMvc mvc, RequestPostProcessor auth, String kind) throws Exception {
        String taxId = "B" + UUID.randomUUID().toString().substring(0, 8);
        String body = mvc.perform(post("/api/organizations").with(auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"kind":"%s","legalName":"Empresa %s SL","taxId":"%s"}
                                """.formatted(kind, taxId, taxId)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    static String vehicle(MockMvc mvc, String orgId, int palletPositions) throws Exception {
        return vehicle(mvc, jwt(), orgId, palletPositions);
    }

    static String vehicle(MockMvc mvc, RequestPostProcessor auth, String orgId, int palletPositions) throws Exception {
        String plate = UUID.randomUUID().toString().substring(0, 7);
        String body = mvc.perform(post("/api/organizations/{id}/vehicles", orgId).with(auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"plate":"%s","payloadKg":24000,"volumeM3":90.00,"palletPositions":%d}
                                """.formatted(plate, palletPositions)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    /** 3 europalés y 1 palé americano de Córdoba a Sevilla el 10/12/2026. */
    static String shipmentCordobaSevilla() {
        return """
                {"pickup":{"location":{"lat":37.8882,"lon":-4.7794},"address":"Córdoba",
                           "from":"2026-12-10T08:00:00Z","to":"2026-12-10T12:00:00Z"},
                 "dropoff":{"location":{"lat":37.3891,"lon":-5.9845},"address":"Sevilla",
                            "from":"2026-12-10T14:00:00Z","to":"2026-12-10T20:00:00Z"},
                 "items":[{"quantity":3,"heightMm":1500,"weightKg":1800},
                          {"pallet":"american","quantity":1,"heightMm":1200,"weightKg":700,"stackable":true}],
                 "targetPriceCents":18000,"notes":"Muelle 3"}
                """;
    }

    /** Alta (y publicación opcional) de un viaje; devuelve su id. */
    static String trip(MockMvc mvc, String orgId, String json, boolean publish) throws Exception {
        return trip(mvc, jwt(), orgId, json, publish);
    }

    static String trip(MockMvc mvc, RequestPostProcessor auth, String orgId, String json, boolean publish) throws Exception {
        String body = mvc.perform(post("/api/organizations/{orgId}/trips", orgId).with(auth)
                        .contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(body, "$.id");
        if (publish) {
            mvc.perform(post("/api/organizations/{orgId}/trips/{id}/publish", orgId, id).with(auth))
                    .andExpect(status().isOk());
        }
        return id;
    }

    /** Alta (y publicación opcional) de una mercancía; devuelve su id. */
    static String shipment(MockMvc mvc, String orgId, String json, boolean publish) throws Exception {
        return shipment(mvc, jwt(), orgId, json, publish);
    }

    static String shipment(MockMvc mvc, RequestPostProcessor auth, String orgId, String json, boolean publish) throws Exception {
        String body = mvc.perform(post("/api/organizations/{orgId}/shipments", orgId).with(auth)
                        .contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(body, "$.id");
        if (publish) {
            mvc.perform(post("/api/organizations/{orgId}/shipments/{id}/publish", orgId, id).with(auth))
                    .andExpect(status().isOk());
        }
        return id;
    }
}
