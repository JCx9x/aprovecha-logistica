package logistica.juncan;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Sin claves de Stripe la plataforma funciona como antes: se reserva sin cobro ni cuenta de Stripe. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class PaymentDisabledApiIntegrationTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    JwtDecoder jwtDecoder;

    @Test
    void sinClavesSeReservaSinCobro() throws Exception {
        String carrier = TestData.organization(mvc, "carrier");
        String vehicle = TestData.vehicle(mvc, carrier, 12);
        String tripId = TestData.trip(mvc, carrier, TripApiIntegrationTest.viajeAlbaceteCadiz(vehicle), true);
        String shipper = TestData.organization(mvc, "shipper");
        String shipmentId = TestData.shipment(mvc, shipper, TestData.shipmentCordobaSevilla(), true);

        mvc.perform(get("/api/organizations/{orgId}/payout-account", carrier).with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentsEnabled").value(false))
                .andExpect(jsonPath("$.status").value("disabled"));
        mvc.perform(post("/api/organizations/{orgId}/payout-account/onboarding-link", carrier).with(jwt()))
                .andExpect(status().isUnprocessableContent());

        // El transportista no tiene cuenta de Stripe y aun así se acepta la oferta
        String matches = mvc.perform(post("/api/organizations/{orgId}/shipments/{id}/matches/search", shipper,
                        shipmentId).with(jwt()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String matchId = JsonPath.<List<String>>read(matches, "$[?(@.trip.id == '" + tripId + "')].id").getFirst();
        String offer = mvc.perform(post("/api/organizations/{orgId}/matches/{matchId}/offers", carrier, matchId)
                        .with(jwt()).contentType(MediaType.APPLICATION_JSON).content("{\"amountCents\":19000}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        mvc.perform(post("/api/organizations/{orgId}/matches/{matchId}/offers/{id}/accept", shipper, matchId,
                JsonPath.read(offer, "$.id")).with(jwt())).andExpect(status().isOk());
        String bookings = mvc.perform(get("/api/organizations/{orgId}/bookings", shipper).param("matchId", matchId)
                        .with(jwt()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String bookingId = JsonPath.read(bookings, "$[0].id");

        mvc.perform(get("/api/organizations/{orgId}/bookings/{id}/payment", shipper, bookingId).with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentsEnabled").value(false))
                .andExpect(jsonPath("$.status").doesNotExist())
                .andExpect(jsonPath("$.canPay").value(false))
                .andExpect(jsonPath("$.feeCents").value(950));
        mvc.perform(post("/api/organizations/{orgId}/bookings/{id}/payment/checkout", shipper, bookingId)
                .with(jwt())).andExpect(status().isUnprocessableContent());
        // Sin secreto de webhook, el endpoint no existe
        mvc.perform(post("/api/public/stripe/webhook").contentType(MediaType.APPLICATION_JSON).content("{}")
                .header("Stripe-Signature", "t=1,v1=x")).andExpect(status().isNotFound());
    }
}
