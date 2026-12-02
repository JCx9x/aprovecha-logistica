package logistica.juncan;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Usuario actual y sus empresas, conductor asignado y llegada/salida de paradas. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class MeAndDriverApiIntegrationTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    JwtDecoder jwtDecoder;

    String sub;
    String orgId;
    String userId;
    String vehicleId;

    JwtRequestPostProcessor owner() {
        return jwt().jwt(j -> j.subject(sub).claim("email", sub + "@example.com").claim("name", "Marta Ruiz"));
    }

    @BeforeEach
    void propietarioConEmpresa() throws Exception {
        sub = "cognito-" + UUID.randomUUID();
        String taxId = "B" + UUID.randomUUID().toString().substring(0, 8);
        String body = mvc.perform(post("/api/organizations").with(owner())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"kind\":\"carrier\",\"legalName\":\"Transportes Ruiz SL\",\"taxId\":\"%s\"}"
                                .formatted(taxId)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        orgId = JsonPath.read(body, "$.id");
        userId = JsonPath.read(mvc.perform(get("/api/me").with(owner()))
                .andReturn().getResponse().getContentAsString(), "$.id");
        vehicleId = TestData.vehicle(mvc, owner(), orgId, 12);
    }

    @Test
    void meDevuelveEmpresasConRol() throws Exception {
        mvc.perform(get("/api/me").with(owner()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(sub + "@example.com"))
                .andExpect(jsonPath("$.fullName").value("Marta Ruiz"))
                .andExpect(jsonPath("$.memberships.length()").value(1))
                .andExpect(jsonPath("$.memberships[0].orgId").value(orgId))
                .andExpect(jsonPath("$.memberships[0].legalName").value("Transportes Ruiz SL"))
                .andExpect(jsonPath("$.memberships[0].kind").value("carrier"))
                .andExpect(jsonPath("$.memberships[0].role").value("owner"));

        mvc.perform(get("/api/organizations/{id}/members", orgId).with(owner()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].userId").value(userId))
                .andExpect(jsonPath("$[0].role").value("owner"));

        // Otro usuario no tiene empresas
        mvc.perform(get("/api/me").with(jwt().jwt(j -> j.subject("otro-" + UUID.randomUUID()))))
                .andExpect(jsonPath("$.memberships.length()").value(0));
        mvc.perform(get("/api/organizations/{id}/members", UUID.randomUUID()).with(owner()))
                .andExpect(status().isNotFound());
    }

    @Test
    void conductorVeSuViajeYMarcaParadas() throws Exception {
        String json = TripApiIntegrationTest.viajeAlbaceteCadiz(vehicleId)
                .replace("\"maxDetourKm\":40,", "\"maxDetourKm\":40,\"driverId\":\"%s\",".formatted(userId));
        String tripId = TestData.trip(mvc, owner(), orgId, json, true);

        String body = mvc.perform(get("/api/me/trips").with(owner()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(tripId))
                .andExpect(jsonPath("$[0].driverId").value(userId))
                .andExpect(jsonPath("$[0].legs.length()").value(3))
                .andReturn().getResponse().getContentAsString();
        String origin = JsonPath.read(body, "$[0].stops[0].id");
        String cordoba = JsonPath.read(body, "$[0].stops[1].id");

        String stops = "/api/organizations/{orgId}/trips/{tripId}/stops/{stopId}/";
        // Sin iniciar el viaje no se marcan paradas
        mvc.perform(post(stops + "arrive", orgId, tripId, origin).with(owner()))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(post("/api/organizations/{orgId}/trips/{id}/start", orgId, tripId).with(owner()))
                .andExpect(status().isOk());

        mvc.perform(post(stops + "depart", orgId, tripId, origin).with(owner()))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(post(stops + "arrive", orgId, tripId, origin).with(owner()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stops[0].arrivedAt").exists());
        mvc.perform(post(stops + "arrive", orgId, tripId, origin).with(owner()))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(post(stops + "depart", orgId, tripId, origin).with(owner()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stops[0].departedAt").exists())
                .andExpect(jsonPath("$.stops[1].arrivedAt").doesNotExist());
        mvc.perform(post(stops + "arrive", orgId, tripId, cordoba).with(owner()))
                .andExpect(status().isOk());
        mvc.perform(post(stops + "arrive", orgId, tripId, UUID.randomUUID()).with(owner()))
                .andExpect(status().isNotFound());

        // Sin conductor, el viaje desaparece de «Mi viaje»
        mvc.perform(put("/api/organizations/{orgId}/trips/{id}/driver", orgId, tripId).with(owner())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"driverId\":null}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.driverId").doesNotExist());
        mvc.perform(get("/api/me/trips").with(owner()))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void conductorTieneQueSerDeLaEmpresa() throws Exception {
        String tripId = TestData.trip(mvc, owner(), orgId, TripApiIntegrationTest.viajeAlbaceteCadiz(vehicleId), false);
        mvc.perform(put("/api/organizations/{orgId}/trips/{id}/driver", orgId, tripId).with(owner())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"driverId\":\"%s\"}".formatted(UUID.randomUUID())))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(put("/api/organizations/{orgId}/trips/{id}/driver", orgId, tripId).with(owner())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"driverId\":\"%s\"}".formatted(userId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.driverId").value(userId));
        // En borrador no aparece en «Mi viaje»
        mvc.perform(get("/api/me/trips").with(owner()))
                .andExpect(jsonPath("$.length()").value(0));
        // Quien se asigna a sí mismo no recibe aviso
        mvc.perform(get("/api/me/notifications").with(owner()))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void asignarConductorLeAvisaYSoloMientrasElViajeNoHaTerminado() throws Exception {
        // Un conductor se une a la empresa con una invitación
        String inviteUrl = JsonPath.read(mvc.perform(post("/api/organizations/{orgId}/driver-invitations", orgId)
                        .with(owner()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.inviteUrl");
        String driverSub = "conductor-" + UUID.randomUUID();
        JwtRequestPostProcessor driver = jwt().jwt(j -> j.subject(driverSub)
                .claim("email", driverSub + "@example.com").claim("name", "Pedro Gil"));
        mvc.perform(post("/api/invitations/{token}/accept", inviteUrl.substring(inviteUrl.lastIndexOf('/') + 1))
                        .with(driver))
                .andExpect(status().is2xxSuccessful());
        String driverId = JsonPath.read(mvc.perform(get("/api/me").with(driver))
                .andReturn().getResponse().getContentAsString(), "$.id");

        String tripId = TestData.trip(mvc, owner(), orgId, TripApiIntegrationTest.viajeAlbaceteCadiz(vehicleId), true);
        mvc.perform(put("/api/organizations/{orgId}/trips/{id}/driver", orgId, tripId).with(owner())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"driverId\":\"%s\"}".formatted(driverId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.driverId").value(driverId));

        // El listado de viajes lleva el conductor y el conductor ve el viaje en «Mi viaje»
        mvc.perform(get("/api/organizations/{orgId}/trips", orgId).with(owner()))
                .andExpect(jsonPath("$[0].driverId").value(driverId));
        mvc.perform(get("/api/me/trips").with(driver))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(tripId));

        // Le llega un aviso; volver a asignarle el mismo viaje no lo repite
        mvc.perform(put("/api/organizations/{orgId}/trips/{id}/driver", orgId, tripId).with(owner())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"driverId\":\"%s\"}".formatted(driverId)))
                .andExpect(status().isOk());
        mvc.perform(get("/api/me/notifications").with(driver))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].kind").value("trip_assigned"))
                .andExpect(jsonPath("$[0].title").value("Te han asignado un viaje"))
                .andExpect(jsonPath("$[0].body").value(org.hamcrest.Matchers.startsWith(
                        "Transportes Ruiz SL te ha asignado el viaje Albacete")))
                .andExpect(jsonPath("$[0].link").value("/viajes/" + tripId));

        // Con el viaje cancelado ya no se cambia el conductor
        mvc.perform(post("/api/organizations/{orgId}/trips/{id}/cancel", orgId, tripId).with(owner()))
                .andExpect(status().isOk());
        mvc.perform(put("/api/organizations/{orgId}/trips/{id}/driver", orgId, tripId).with(owner())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"driverId\":null}"))
                .andExpect(status().isUnprocessableContent());
    }
}
