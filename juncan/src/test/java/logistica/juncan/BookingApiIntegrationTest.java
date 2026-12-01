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

    // --- E9-4: cancelación ---

    @Test
    void cancelarLiberaElViajeYLaMercanciaSePuedeVolverAReservar() throws Exception {
        String shipmentId = TestData.shipment(mvc, shipper, TestData.shipmentCordobaSevilla(), true);
        String matchId = matchFor(shipmentId);
        accept(shipper, matchId, offer(carrier, matchId, 19000)).andExpect(status().isOk());
        String list = mvc.perform(get("/api/organizations/{orgId}/bookings", carrier).param("matchId", matchId)
                        .with(jwt()))
                .andExpect(jsonPath("$[0].cancellation.canCancel").value(true))
                .andExpect(jsonPath("$[0].cancellation.feeCents").value(0)) // el transportista no paga penalización
                .andExpect(jsonPath("$[0].incidents.length()").value(0))
                .andReturn().getResponse().getContentAsString();
        String bookingId = JsonPath.read(list, "$[0].id");
        mvc.perform(get("/api/organizations/{orgId}/bookings/{id}", shipper, bookingId).with(jwt()))
                .andExpect(jsonPath("$.cancellation.freeUntil").value("2026-12-09T08:00:00Z"));

        // Otra empresa no puede cancelarla
        String otra = TestData.organization(mvc, "shipper");
        mvc.perform(post("/api/organizations/{orgId}/bookings/{id}/cancel", otra, bookingId).with(jwt()))
                .andExpect(status().isNotFound());

        mvc.perform(post("/api/organizations/{orgId}/bookings/{id}/cancel", carrier, bookingId).with(jwt())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Avería del camión\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("cancelled"))
                .andExpect(jsonPath("$.cancellation.canCancel").value(false))
                .andExpect(jsonPath("$.cancellation.cancelledBy").value("carrier"))
                .andExpect(jsonPath("$.cancellation.reason").value("Avería del camión"))
                .andExpect(jsonPath("$.cancellation.cancelledAt").exists())
                .andExpect(jsonPath("$.events[1].toStatus").value("cancelled"))
                .andExpect(jsonPath("$.events[1].note").value("Cancelada por el transportista: Avería del camión"));
        mvc.perform(post("/api/organizations/{orgId}/bookings/{id}/cancel", shipper, bookingId).with(jwt()))
                .andExpect(status().isUnprocessableContent());

        // El viaje recupera sus paradas y su capacidad; la mercancía vuelve a estar abierta
        mvc.perform(get("/api/organizations/{orgId}/trips/{id}", carrier, tripId).with(jwt()))
                .andExpect(jsonPath("$.stops.length()").value(4))
                .andExpect(jsonPath("$.legs.length()").value(3))
                .andExpect(jsonPath("$.legs[1].freePositions").value(8));
        mvc.perform(get("/api/organizations/{orgId}/shipments/{id}", shipper, shipmentId).with(jwt()))
                .andExpect(jsonPath("$.status").value("open"));
        mvc.perform(get("/api/organizations/{orgId}/matches/{id}", shipper, matchId).with(jwt()))
                .andExpect(jsonPath("$.status").value("rejected"));

        // Con otro transportista, la misma mercancía se reserva de nuevo
        String otroCarrier = TestData.organization(mvc, "carrier");
        String otroViaje = TestData.trip(mvc, otroCarrier,
                TripApiIntegrationTest.viajeAlbaceteCadiz(TestData.vehicle(mvc, otroCarrier, 12)), true);
        String body = mvc.perform(post("/api/organizations/{orgId}/shipments/{id}/matches/search", shipper,
                        shipmentId).with(jwt()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String otroMatch = JsonPath.<List<String>>read(body, "$[?(@.trip.id == '" + otroViaje + "')].id").getFirst();
        accept(shipper, otroMatch, offer(otroCarrier, otroMatch, 18000)).andExpect(status().isOk());
    }

    @Test
    void unaIncidenciaLaAbreUnaParteYQuedaEnLaReserva() throws Exception {
        String shipmentId = TestData.shipment(mvc, shipper, TestData.shipmentCordobaSevilla(), true);
        String matchId = matchFor(shipmentId);
        accept(shipper, matchId, offer(carrier, matchId, 19000)).andExpect(status().isOk());
        String list = mvc.perform(get("/api/organizations/{orgId}/bookings", shipper).param("matchId", matchId)
                        .with(jwt()))
                .andReturn().getResponse().getContentAsString();
        String bookingId = JsonPath.read(list, "$[0].id");
        String path = "/api/organizations/{orgId}/bookings/{id}/incidents";

        mvc.perform(post(path, shipper, bookingId).with(jwt()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"kind\":\"delay\",\"description\":\" \"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post(path, shipper, bookingId).with(jwt()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"kind\":\"robo\",\"description\":\"x\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post(path, TestData.organization(mvc, "shipper"), bookingId).with(jwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"kind\":\"delay\",\"description\":\"Llega tarde\"}"))
                .andExpect(status().isNotFound());

        mvc.perform(post(path, shipper, bookingId).with(jwt()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"kind\":\"delay\",\"description\":\"El camión no ha llegado al muelle\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.kind").value("delay"))
                .andExpect(jsonPath("$.openedBy").value("shipper"))
                .andExpect(jsonPath("$.blocksPayout").value(true))
                .andExpect(jsonPath("$.createdAt").exists())
                .andExpect(jsonPath("$.resolvedAt").doesNotExist());
        mvc.perform(get("/api/organizations/{orgId}/bookings/{id}", carrier, bookingId).with(jwt()))
                .andExpect(jsonPath("$.status").value("confirmed"))
                .andExpect(jsonPath("$.incidents.length()").value(1))
                .andExpect(jsonPath("$.incidents[0].description").value("El camión no ha llegado al muelle"))
                .andExpect(jsonPath("$.events[1].note").value("Incidencia abierta por el cargador: Retraso"));

        // En una reserva cancelada ya no se abren incidencias
        mvc.perform(post("/api/organizations/{orgId}/bookings/{id}/cancel", shipper, bookingId).with(jwt()))
                .andExpect(status().isOk());
        mvc.perform(post(path, shipper, bookingId).with(jwt()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"kind\":\"other\",\"description\":\"x\"}"))
                .andExpect(status().isUnprocessableContent());
    }
}
