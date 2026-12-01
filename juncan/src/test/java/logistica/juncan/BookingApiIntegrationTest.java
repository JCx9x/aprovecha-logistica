package logistica.juncan;

import static org.assertj.core.api.Assertions.assertThat;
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

/** Reserva que nace al aceptar una oferta (E9). */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class BookingApiIntegrationTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    JwtDecoder jwtDecoder;

    String carrier;
    String shipper;
    String tripId;

    @BeforeEach
    void viaje() throws Exception {
        carrier = TestData.organization(mvc, "carrier");
        String vehicle = TestData.vehicle(mvc, carrier, 12);
        // Albacete → Córdoba → Sevilla → Cádiz con 4 posiciones propias entre Córdoba y Sevilla
        tripId = TestData.trip(mvc, carrier, TripApiIntegrationTest.viajeAlbaceteCadiz(vehicle), true);
        shipper = TestData.organization(mvc, "shipper");
    }

    /** Publica una mercancía Córdoba → Sevilla (5 posiciones) y devuelve su coincidencia con el viaje. */
    private String matchFor(String shipmentId) throws Exception {
        String body = mvc.perform(post("/api/organizations/{orgId}/shipments/{id}/matches/search", shipper,
                        shipmentId).with(jwt()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<String> ids = JsonPath.read(body, "$[?(@.trip.id == '" + tripId + "')].id");
        return ids.getFirst();
    }

    private String offer(String orgId, String matchId, int cents) throws Exception {
        String body = mvc.perform(post("/api/organizations/{orgId}/matches/{matchId}/offers", orgId, matchId)
                        .with(jwt()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amountCents\":%d}".formatted(cents)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private org.springframework.test.web.servlet.ResultActions accept(String orgId, String matchId, String offerId)
            throws Exception {
        return mvc.perform(post("/api/organizations/{orgId}/matches/{matchId}/offers/{id}/accept", orgId, matchId,
                offerId).with(jwt()));
    }

    @Test
    void aceptarCreaLaReservaYOcupaElViaje() throws Exception {
        String shipmentId = TestData.shipment(mvc, shipper, TestData.shipmentCordobaSevilla(), true);
        String matchId = matchFor(shipmentId);
        String offerId = offer(carrier, matchId, 19000);

        accept(shipper, matchId, offerId).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("accepted"));

        String list = mvc.perform(get("/api/organizations/{orgId}/bookings", shipper)
                        .param("matchId", matchId).with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].status").value("confirmed"))
                .andExpect(jsonPath("$[0].myRole").value("shipper"))
                .andExpect(jsonPath("$[0].offerId").value(offerId))
                .andExpect(jsonPath("$[0].priceCents").value(19000))
                .andExpect(jsonPath("$[0].platformFeeCents").value(950)) // 5 % por defecto
                .andExpect(jsonPath("$[0].termsVersion").isString())
                .andExpect(jsonPath("$[0].confirmedAt").exists())
                .andExpect(jsonPath("$[0].trip.id").value(tripId))
                .andExpect(jsonPath("$[0].trip.vehiclePlate").isString())
                .andExpect(jsonPath("$[0].shipment.totalPositions").value(5))
                .andExpect(jsonPath("$[0].pickup.kind").value("pickup"))
                .andExpect(jsonPath("$[0].pickup.address").value("Córdoba"))
                .andExpect(jsonPath("$[0].dropoff.kind").value("dropoff"))
                .andExpect(jsonPath("$[0].dropoff.address").value("Sevilla"))
                .andExpect(jsonPath("$[0].events[0].toStatus").value("confirmed"))
                .andReturn().getResponse().getContentAsString();
        String bookingId = JsonPath.read(list, "$[0].id");

        // El transportista ve la misma reserva con su papel
        mvc.perform(get("/api/organizations/{orgId}/bookings/{id}", carrier, bookingId).with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.myRole").value("carrier"))
                .andExpect(jsonPath("$.carrier.orgId").value(carrier))
                .andExpect(jsonPath("$.shipper.orgId").value(shipper));

        // La mercancía queda reservada
        mvc.perform(get("/api/organizations/{orgId}/shipments/{id}", shipper, shipmentId).with(jwt()))
                .andExpect(jsonPath("$.status").value("booked"));

        // El viaje tiene las dos paradas nuevas entre Córdoba y Sevilla y la carga de la reserva:
        // 12 posiciones - 4 propias - 5 de la reserva = 3 libres en ese tramo
        String trip = mvc.perform(get("/api/organizations/{orgId}/trips/{id}", carrier, tripId).with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stops.length()").value(6))
                .andExpect(jsonPath("$.stops[2].kind").value("pickup"))
                .andExpect(jsonPath("$.stops[3].kind").value("dropoff"))
                .andExpect(jsonPath("$.stops[4].address").value("Sevilla"))
                .andExpect(jsonPath("$.legs.length()").value(5))
                .andExpect(jsonPath("$.legs[2].freePositions").value(3))
                .andExpect(jsonPath("$.legs[0].freePositions").value(12))
                .andExpect(jsonPath("$.legs[4].freePositions").value(12))
                .andReturn().getResponse().getContentAsString();
        List<String> bookingLoads = JsonPath.read(trip, "$.loads[?(@.source == 'booking')].bookingId");
        assertThat(bookingLoads).containsExactly(bookingId);
    }

    @Test
    void siYaNoCabeNoSeAceptaLaOferta() throws Exception {
        // Dos mercancías de 5 posiciones casan con un tramo que tiene 8 libres
        String first = TestData.shipment(mvc, shipper, TestData.shipmentCordobaSevilla(), true);
        String second = TestData.shipment(mvc, shipper, TestData.shipmentCordobaSevilla(), true);
        String firstMatch = matchFor(first);
        String secondMatch = matchFor(second);
        String firstOffer = offer(carrier, firstMatch, 18000);
        String secondOffer = offer(carrier, secondMatch, 18000);

        accept(shipper, firstMatch, firstOffer).andExpect(status().isOk());
        accept(shipper, secondMatch, secondOffer).andExpect(status().isUnprocessableContent());

        // Se deshace todo: la oferta sigue pendiente, sin reserva y la mercancía sin reservar
        mvc.perform(get("/api/organizations/{orgId}/matches/{matchId}/offers", shipper, secondMatch).with(jwt()))
                .andExpect(jsonPath("$[0].status").value("pending"));
        mvc.perform(get("/api/organizations/{orgId}/bookings", shipper).param("matchId", secondMatch).with(jwt()))
                .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/organizations/{orgId}/shipments/{id}", shipper, second).with(jwt()))
                .andExpect(jsonPath("$.status").value("matched"));
    }

    @Test
    void soloLasDosPartesVenLaReserva() throws Exception {
        String shipmentId = TestData.shipment(mvc, shipper, TestData.shipmentCordobaSevilla(), true);
        String matchId = matchFor(shipmentId);
        accept(carrier, matchId, offer(shipper, matchId, 18000)).andExpect(status().isOk());
        String list = mvc.perform(get("/api/organizations/{orgId}/bookings", carrier).with(jwt()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<String> ids = JsonPath.read(list, "$[?(@.matchId == '" + matchId + "')].id");
        String bookingId = ids.getFirst();

        String other = TestData.organization(mvc, "shipper");
        mvc.perform(get("/api/organizations/{orgId}/bookings/{id}", other, bookingId).with(jwt()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/organizations/{orgId}/bookings", other).with(jwt()))
                .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/organizations/{orgId}/bookings/{id}", carrier, UUID.randomUUID()).with(jwt()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/organizations/{orgId}/bookings", carrier).param("status", "nope").with(jwt()))
                .andExpect(status().isBadRequest());
    }
}
