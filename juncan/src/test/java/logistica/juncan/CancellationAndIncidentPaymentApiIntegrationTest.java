package logistica.juncan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.stripe.net.Webhook;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import logistica.juncan.payments.PaymentProviderException;
import logistica.juncan.payments.StripeApi;
import logistica.juncan.payments.StripeApi.AccountState;
import logistica.juncan.payments.StripeApi.CheckoutSession;
import logistica.juncan.payments.StripeApi.RefundRequest;
import logistica.juncan.payments.StripeApi.TransferRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Dinero de una reserva cancelada (E9-4) o con incidencia (E11-4), con la API de Stripe en un
 * mock. El plazo de cancelación gratuita es enorme para que el cargador siempre cancele «tarde»
 * (penalización del 20 % por defecto); la regla del plazo se prueba en {@code CancellationPolicyTest}.
 */
@SpringBootTest(properties = {
        "juncan.payments.stripe.secret-key=sk_test_ficticia",
        "juncan.payments.stripe.webhook-secret=whsec_tests",
        "juncan.bookings.cancellation.free-hours=1000000",
        "juncan.payments.payout-delay-hours=0"})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class CancellationAndIncidentPaymentApiIntegrationTest {

    static final String WEBHOOK_SECRET = "whsec_tests";
    static final RequestPostProcessor OPERATOR = jwt().jwt(j -> j.claim("cognito:groups", List.of("operators")));

    @Autowired
    MockMvc mvc;

    @MockitoBean
    JwtDecoder jwtDecoder;

    @MockitoBean
    StripeApi stripe;

    String carrier;
    String shipper;
    String tripId;
    String account;
    String paymentIntent;

    @BeforeEach
    void partes() throws Exception {
        carrier = TestData.organization(mvc, "carrier");
        String vehicle = TestData.vehicle(mvc, carrier, 12);
        tripId = TestData.trip(mvc, carrier, TripApiIntegrationTest.viajeAlbaceteCadiz(vehicle), true);
        shipper = TestData.organization(mvc, "shipper");
        account = "acct_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        paymentIntent = "pi_" + UUID.randomUUID();
    }

    // --- Ayudas ---

    private ResultActions webhook(String payload) throws Exception {
        long now = System.currentTimeMillis() / 1000;
        String signature = "t=%d,v1=%s".formatted(now,
                Webhook.Util.computeHmacSha256(WEBHOOK_SECRET, now + "." + payload));
        return mvc.perform(post("/api/public/stripe/webhook").contentType(MediaType.APPLICATION_JSON)
                .header("Stripe-Signature", signature).content(payload));
    }

    private static String event(String type, String object) {
        return """
                {"id":"evt_%s","object":"event","type":"%s","data":{"object":%s}}"""
                .formatted(UUID.randomUUID(), type, object);
    }

    /** Transportista con cobros activos, reserva aceptada por 190 € y pagada por el cargador. */
    private String reservaPagada() throws Exception {
        when(stripe.createExpressAccount(eq(UUID.fromString(carrier)), anyString(), eq("ES"))).thenReturn(account);
        when(stripe.createOnboardingLink(eq(account), anyString(), anyString())).thenReturn("https://connect.x");
        when(stripe.retrieveAccount(account)).thenReturn(new AccountState(false, false, false));
        mvc.perform(post("/api/organizations/{orgId}/payout-account/onboarding-link", carrier).with(jwt()))
                .andExpect(status().isOk());
        webhook(event("account.updated", """
                {"id":"%s","object":"account","details_submitted":true,"payouts_enabled":true,
                 "capabilities":{"transfers":"active"}}""".formatted(account))).andExpect(status().isOk());

        String shipmentId = TestData.shipment(mvc, shipper, TestData.shipmentCordobaSevilla(), true);
        String matches = mvc.perform(post("/api/organizations/{orgId}/shipments/{id}/matches/search", shipper,
                        shipmentId).with(jwt()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String matchId = JsonPath.<List<String>>read(matches, "$[?(@.trip.id == '" + tripId + "')].id").getFirst();
        String offer = mvc.perform(post("/api/organizations/{orgId}/matches/{matchId}/offers", carrier, matchId)
                        .with(jwt()).contentType(MediaType.APPLICATION_JSON).content("{\"amountCents\":19000}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        mvc.perform(post("/api/organizations/{orgId}/matches/{matchId}/offers/{id}/accept", shipper, matchId,
                JsonPath.read(offer, "$.id")).with(jwt())).andExpect(status().isOk());
        String list = mvc.perform(get("/api/organizations/{orgId}/bookings", shipper).param("matchId", matchId)
                        .with(jwt()))
                .andReturn().getResponse().getContentAsString();
        String bookingId = JsonPath.read(list, "$[0].id");

        String session = "cs_test_" + UUID.randomUUID();
        when(stripe.createCheckoutSession(any())).thenReturn(new CheckoutSession(session,
                "https://checkout.stripe.com/c/pay/" + session, OffsetDateTime.now(ZoneOffset.UTC).plusMinutes(30)));
        mvc.perform(post("/api/organizations/{orgId}/bookings/{id}/payment/checkout", shipper, bookingId)
                .with(jwt())).andExpect(status().isOk());
        webhook(event("checkout.session.completed", """
                {"id":"%s","object":"checkout.session","status":"complete","payment_status":"paid",
                 "payment_intent":"%s"}""".formatted(session, paymentIntent))).andExpect(status().isOk());
        return bookingId;
    }

    private ResultActions payment(String orgId, String bookingId) throws Exception {
        return mvc.perform(get("/api/organizations/{orgId}/bookings/{id}/payment", orgId, bookingId).with(jwt()));
    }

    private String openIncident(String orgId, String bookingId, String kind) throws Exception {
        String body = mvc.perform(post("/api/organizations/{orgId}/bookings/{id}/incidents", orgId, bookingId)
                        .with(jwt()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"kind\":\"%s\",\"description\":\"Faltan dos palés\"}".formatted(kind)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private ResultActions resolve(String incidentId, String outcome) throws Exception {
        return mvc.perform(post("/api/operator/incidents/{id}/resolve", incidentId).with(OPERATOR)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"outcome\":\"%s\",\"resolution\":\"Revisado con las dos partes\"}".formatted(outcome)));
    }

    private void recogerYEntregar(String bookingId) throws Exception {
        mvc.perform(post("/api/organizations/{orgId}/trips/{id}/start", carrier, tripId).with(jwt()))
                .andExpect(status().isOk());
        mvc.perform(multipart("/api/organizations/{orgId}/bookings/{id}/pickup", carrier, bookingId)
                        .file(new MockMultipartFile("photos", "a.jpg", "image/jpeg", OperationApiIntegrationTest.JPEG))
                        .with(jwt()))
                .andExpect(status().isOk());
        mvc.perform(multipart("/api/organizations/{orgId}/bookings/{id}/dropoff", carrier, bookingId)
                        .file(new MockMultipartFile("signature", "f.png", "image/png", OperationApiIntegrationTest.PNG))
                        .param("receiverName", "Ana Ruiz").with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("delivered"));
    }

    // --- E9-4: cancelación ---

    @Test
    void elCargadorCancelaTardeYRecuperaElPrecioMenosLaPenalizacion() throws Exception {
        String bookingId = reservaPagada();
        mvc.perform(get("/api/organizations/{orgId}/bookings/{id}", shipper, bookingId).with(jwt()))
                .andExpect(jsonPath("$.status").value("paid"))
                .andExpect(jsonPath("$.cancellation.canCancel").value(true))
                .andExpect(jsonPath("$.cancellation.feeCents").value(3800));

        when(stripe.createRefund(any())).thenReturn("re_1");
        when(stripe.createTransfer(any())).thenReturn("tr_1");
        mvc.perform(post("/api/organizations/{orgId}/bookings/{id}/cancel", shipper, bookingId).with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("cancelled"))
                .andExpect(jsonPath("$.cancellation.cancelledBy").value("shipper"))
                .andExpect(jsonPath("$.cancellation.feeCents").value(3800));

        ArgumentCaptor<RefundRequest> refund = ArgumentCaptor.forClass(RefundRequest.class);
        verify(stripe).createRefund(refund.capture());
        assertThat(refund.getValue().amountCents()).isEqualTo(15200);
        assertThat(refund.getValue().paymentIntentId()).isEqualTo(paymentIntent);
        ArgumentCaptor<TransferRequest> transfer = ArgumentCaptor.forClass(TransferRequest.class);
        verify(stripe).createTransfer(transfer.capture());
        assertThat(transfer.getValue().amountCents()).isEqualTo(3800);
        assertThat(transfer.getValue().destinationAccount()).isEqualTo(account);

        payment(shipper, bookingId)
                .andExpect(jsonPath("$.status").value("refunded"))
                .andExpect(jsonPath("$.refundedCents").value(15200))
                .andExpect(jsonPath("$.refundedAt").exists())
                .andExpect(jsonPath("$.canPay").value(false))
                .andExpect(jsonPath("$.failureReason").doesNotExist());
    }

    @Test
    void siCancelaElTransportistaElCargadorRecuperaTodo() throws Exception {
        String bookingId = reservaPagada();
        when(stripe.createRefund(any())).thenReturn("re_2");
        mvc.perform(post("/api/organizations/{orgId}/bookings/{id}/cancel", carrier, bookingId).with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cancellation.feeCents").value(0));
        ArgumentCaptor<RefundRequest> refund = ArgumentCaptor.forClass(RefundRequest.class);
        verify(stripe).createRefund(refund.capture());
        assertThat(refund.getValue().amountCents()).isEqualTo(19000);
        verify(stripe, never()).createTransfer(any());
        payment(shipper, bookingId).andExpect(jsonPath("$.refundedCents").value(19000));
    }

    @Test
    void siElReembolsoFallaElOperadorLoReintenta() throws Exception {
        String bookingId = reservaPagada();
        when(stripe.createRefund(any())).thenThrow(new PaymentProviderException("Stripe caído", null));
        mvc.perform(post("/api/organizations/{orgId}/bookings/{id}/cancel", carrier, bookingId).with(jwt()))
                .andExpect(status().isOk());
        payment(shipper, bookingId)
                .andExpect(jsonPath("$.status").value("held"))
                .andExpect(jsonPath("$.failureReason").value("Stripe caído"));

        mvc.perform(post("/api/operator/bookings/{id}/payment/refund", bookingId).with(jwt()))
                .andExpect(status().isForbidden());
        doReturn("re_3").when(stripe).createRefund(any());
        mvc.perform(post("/api/operator/bookings/{id}/payment/refund", bookingId).with(OPERATOR))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("refunded"))
                .andExpect(jsonPath("$.refundedCents").value(19000));
    }

    @Test
    void trasLaRecogidaNoSeCancela() throws Exception {
        String bookingId = reservaPagada();
        when(stripe.createTransfer(any())).thenReturn("tr_4");
        recogerYEntregar(bookingId);
        mvc.perform(post("/api/organizations/{orgId}/bookings/{id}/cancel", shipper, bookingId).with(jwt()))
                .andExpect(status().isUnprocessableContent());
        verify(stripe, never()).createRefund(any());
    }

    // --- E11-4: incidencias ---

    @Test
    void unaIncidenciaRetieneLaTransferenciaHastaQueElOperadorLaResuelve() throws Exception {
        String bookingId = reservaPagada();
        String incidentId = openIncident(shipper, bookingId, "missing");
        when(stripe.createTransfer(any())).thenReturn("tr_5");
        recogerYEntregar(bookingId);

        verify(stripe, never()).createTransfer(any());
        payment(carrier, bookingId)
                .andExpect(jsonPath("$.status").value("held"))
                .andExpect(jsonPath("$.blockedByIncident").value(true))
                .andExpect(jsonPath("$.failureReason").value("Transferencia retenida: hay una incidencia abierta"));
        // El reintento manual tampoco la libera
        mvc.perform(post("/api/operator/bookings/{id}/payment/release", bookingId).with(OPERATOR))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("held"));
        verify(stripe, never()).createTransfer(any());

        // El operador la ve en su lista; una empresa no
        mvc.perform(get("/api/operator/incidents").with(jwt())).andExpect(status().isForbidden());
        mvc.perform(get("/api/operator/incidents").with(OPERATOR))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.incident.id == '%s')].bookingId".formatted(incidentId)).value(bookingId))
                .andExpect(jsonPath("$[?(@.incident.id == '%s')].route".formatted(incidentId))
                        .value("Córdoba → Sevilla"));

        mvc.perform(post("/api/operator/incidents/{id}/resolve", incidentId).with(OPERATOR)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"outcome\":\"release\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/operator/incidents/{id}/resolve", UUID.randomUUID()).with(OPERATOR)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"outcome\":\"release\",\"resolution\":\"x\"}"))
                .andExpect(status().isNotFound());
        resolve(incidentId, "release").andExpect(status().isOk())
                .andExpect(jsonPath("$.incident.outcome").value("release"))
                .andExpect(jsonPath("$.incident.resolvedAt").exists());
        resolve(incidentId, "release").andExpect(status().isUnprocessableContent());

        ArgumentCaptor<TransferRequest> transfer = ArgumentCaptor.forClass(TransferRequest.class);
        verify(stripe).createTransfer(transfer.capture());
        assertThat(transfer.getValue().amountCents()).isEqualTo(18050);
        payment(carrier, bookingId)
                .andExpect(jsonPath("$.status").value("released"))
                .andExpect(jsonPath("$.blockedByIncident").value(false));
        mvc.perform(get("/api/operator/incidents").with(OPERATOR))
                .andExpect(jsonPath("$[?(@.incident.id == '%s')]".formatted(incidentId)).isEmpty());
    }

    @Test
    void unaIncidenciaResueltaConReembolsoDevuelveElPagoYNoSeTransfiere() throws Exception {
        String bookingId = reservaPagada();
        String incidentId = openIncident(carrier, bookingId, "no_show");
        when(stripe.createRefund(any())).thenReturn("re_6");
        resolve(incidentId, "refund").andExpect(status().isOk());

        ArgumentCaptor<RefundRequest> refund = ArgumentCaptor.forClass(RefundRequest.class);
        verify(stripe).createRefund(refund.capture());
        assertThat(refund.getValue().amountCents()).isEqualTo(19000);
        payment(shipper, bookingId).andExpect(jsonPath("$.status").value("refunded"));

        recogerYEntregar(bookingId);
        verify(stripe, never()).createTransfer(any());
    }

    @Test
    void noSeReembolsaUnPagoYaTransferido() throws Exception {
        String bookingId = reservaPagada();
        when(stripe.createTransfer(any())).thenReturn("tr_7");
        recogerYEntregar(bookingId);
        payment(carrier, bookingId).andExpect(jsonPath("$.status").value("released"));

        String incidentId = openIncident(shipper, bookingId, "damage");
        resolve(incidentId, "refund").andExpect(status().isUnprocessableContent());
        verify(stripe, never()).createRefund(any());
        // La incidencia sigue abierta para resolverla de otra forma
        mvc.perform(get("/api/organizations/{orgId}/bookings/{id}", shipper, bookingId).with(jwt()))
                .andExpect(jsonPath("$.incidents[0].resolvedAt").doesNotExist());
        resolve(incidentId, "release").andExpect(status().isOk());
    }
}
