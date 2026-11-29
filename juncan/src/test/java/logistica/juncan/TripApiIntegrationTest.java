package logistica.juncan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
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

/** Viajes, paradas, cargas propias y capacidad por tramo (E3-2, E6-2). */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class TripApiIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @MockitoBean
    JwtDecoder jwtDecoder;

    String orgId;
    String vehicleId;

    @BeforeEach
    void empresaConVehiculo() throws Exception {
        orgId = TestData.organization(mvc, "carrier");
        // Tráiler con 12 posiciones libres, como el ejemplo de la presentación
        vehicleId = TestData.vehicle(mvc, orgId, 12);
    }

    /** Albacete → Córdoba → Sevilla → Cádiz con 4 palés propios entre Córdoba y Sevilla: 12 / 8 / 12. */
    static String viajeAlbaceteCadiz(String vehicleId) {
        return """
                {"vehicleId":"%s","departureAt":"2026-12-10T06:00:00Z","maxDetourKm":40,
                 "stops":[
                   {"location":{"lat":38.9943,"lon":-1.8585},"address":"Albacete"},
                   {"location":{"lat":37.8882,"lon":-4.7794},"address":"Córdoba"},
                   {"location":{"lat":37.3891,"lon":-5.9845},"address":"Sevilla"},
                   {"location":{"lat":36.5271,"lon":-6.2886},"address":"Cádiz",
                    "windowStart":"2026-12-10T16:00:00Z","windowEnd":"2026-12-10T18:00:00Z"}],
                 "ownLoads":[{"pickupStopIndex":1,"dropoffStopIndex":2,"palletPositions":4,
                              "weightKg":3000,"volumeM3":8.5}]}
                """.formatted(vehicleId);
    }

    @Test
    void creaViajeConCapacidadPorTramo() throws Exception {
        String body = mvc.perform(post("/api/organizations/{orgId}/trips", orgId).with(jwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(viajeAlbaceteCadiz(vehicleId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("draft"))
                .andExpect(jsonPath("$.maxDetourKm").value(40))
                .andExpect(jsonPath("$.maxDetourMin").value(45))
                .andExpect(jsonPath("$.createdAt").exists())
                .andExpect(jsonPath("$.routeLengthM").isNumber())
                .andExpect(jsonPath("$.stops.length()").value(4))
                .andExpect(jsonPath("$.stops[0].kind").value("origin"))
                .andExpect(jsonPath("$.stops[1].kind").value("own_stop"))
                .andExpect(jsonPath("$.stops[3].kind").value("destination"))
                .andExpect(jsonPath("$.stops[3].location.lat").value(36.5271))
                .andExpect(jsonPath("$.loads[0].source").value("own"))
                .andExpect(jsonPath("$.legs.length()").value(3))
                .andExpect(jsonPath("$.legs[0].freePositions").value(12))
                .andExpect(jsonPath("$.legs[1].freePositions").value(8))
                .andExpect(jsonPath("$.legs[1].freeWeightKg").value(21000))
                .andExpect(jsonPath("$.legs[1].freeVolumeM3").value(81.5))
                .andExpect(jsonPath("$.legs[2].freePositions").value(12))
                .andReturn().getResponse().getContentAsString();
        String tripId = JsonPath.read(body, "$.id");

        // La ruta provisional (línea entre paradas) mide algo más de 500 km
        Integer length = JsonPath.read(body, "$.routeLengthM");
        assertThat(length).isBetween(450_000, 650_000);
        // Los tramos se guardan con geometría para el matching
        assertThat(jdbc.queryForObject(
                "select count(*) from trip_legs where trip_id = ?::uuid and geom is not null", Integer.class,
                tripId)).isEqualTo(3);

        mvc.perform(get("/api/organizations/{orgId}/trips/{id}", orgId, tripId).with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.legs[1].freePositions").value(8));

        mvc.perform(post("/api/organizations/{orgId}/trips/{id}/publish", orgId, tripId).with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("published"));

        mvc.perform(get("/api/organizations/{orgId}/trips", orgId).param("status", "published").with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].originAddress").value("Albacete"))
                .andExpect(jsonPath("$[0].destinationAddress").value("Cádiz"));

        mvc.perform(get("/api/organizations/{orgId}/trips", orgId).param("status", "draft").with(jwt()))
                .andExpect(jsonPath("$.length()").value(0));

        // Un viaje publicado no puede volver a publicarse
        mvc.perform(post("/api/organizations/{orgId}/trips/{id}/publish", orgId, tripId).with(jwt()))
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void rechazaCargaQueNoCabe() throws Exception {
        mvc.perform(post("/api/organizations/{orgId}/trips", orgId).with(jwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(viajeAlbaceteCadiz(vehicleId).replace("\"palletPositions\":4", "\"palletPositions\":13")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(containsString("Córdoba → Sevilla")));
    }

    @Test
    void rechazaCargaConEntregaAntesDeRecogida() throws Exception {
        mvc.perform(post("/api/organizations/{orgId}/trips", orgId).with(jwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(viajeAlbaceteCadiz(vehicleId).replace("\"pickupStopIndex\":1", "\"pickupStopIndex\":2")))
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void cargadorNoPublicaViajes() throws Exception {
        String shipper = TestData.organization(mvc, "shipper");
        String shipperVehicle = TestData.vehicle(mvc, shipper, 33);
        mvc.perform(post("/api/organizations/{orgId}/trips", shipper).with(jwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(viajeAlbaceteCadiz(shipperVehicle)))
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void vehiculoDeOtraEmpresaDa404() throws Exception {
        String other = TestData.organization(mvc, "carrier");
        String otherVehicle = TestData.vehicle(mvc, other, 33);
        mvc.perform(post("/api/organizations/{orgId}/trips", orgId).with(jwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(viajeAlbaceteCadiz(otherVehicle)))
                .andExpect(status().isNotFound());
    }

    @Test
    void viajeDeOtraEmpresaDa404() throws Exception {
        String body = mvc.perform(post("/api/organizations/{orgId}/trips", orgId).with(jwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(viajeAlbaceteCadiz(vehicleId)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String tripId = JsonPath.read(body, "$.id");
        String other = TestData.organization(mvc, "carrier");

        mvc.perform(get("/api/organizations/{orgId}/trips/{id}", other, tripId).with(jwt()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/organizations/{orgId}/trips/{id}", orgId, UUID.randomUUID()).with(jwt()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/organizations/{orgId}/trips", UUID.randomUUID()).with(jwt()))
                .andExpect(status().isNotFound());
    }

    @Test
    void validaPeticion() throws Exception {
        // Una sola parada
        mvc.perform(post("/api/organizations/{orgId}/trips", orgId).with(jwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"vehicleId":"%s","departureAt":"2026-12-10T06:00:00Z",
                                 "stops":[{"location":{"lat":38.99,"lon":-1.85},"address":"Albacete"}]}
                                """.formatted(vehicleId)))
                .andExpect(status().isBadRequest());
        // Latitud fuera de rango
        mvc.perform(post("/api/organizations/{orgId}/trips", orgId).with(jwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(viajeAlbaceteCadiz(vehicleId).replace("38.9943", "98.9943")))
                .andExpect(status().isBadRequest());
        // Estado desconocido en el filtro
        mvc.perform(get("/api/organizations/{orgId}/trips", orgId).param("status", "nope").with(jwt()))
                .andExpect(status().isBadRequest());
    }
}
