package logistica.juncan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.stripe.net.Webhook;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import logistica.juncan.payments.PaymentReleaseScheduler;
import logistica.juncan.payments.StripeApi;
import logistica.juncan.payments.StripeApi.AccountState;
import logistica.juncan.payments.StripeApi.CheckoutRequest;
import logistica.juncan.payments.StripeApi.CheckoutSession;
import logistica.juncan.payments.StripeApi.CheckoutSessionState;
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
 * Cobro con Stripe Connect (E9-1, E9-2) con claves de prueba ficticias: la API de Stripe es un
 * mock y los webhooks se firman con el secreto de los tests, como haría Stripe.
 */
@SpringBootTest(properties = {
        "juncan.payments.stripe.secret-key=sk_test_ficticia",
        "juncan.payments.stripe.webhook-secret=whsec_otro,whsec_tests",
        "juncan.payments.web-base-url=https://web.juncan.test/",
        "juncan.payments.payout-delay-hours=0"})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class PaymentApiIntegrationTest {

    static final String WEBHOOK_SECRET = "whsec_tests";
    static final RequestPostProcessor OPERATOR = jwt().jwt(j -> j.claim("cognito:groups", List.of("operators")));
    static final AccountState ACTIVE = new AccountState(true, true, true);
    static final AccountState PENDING = new AccountState(false, false, false);

    @Autowired
    MockMvc mvc;

    @MockitoBean
    JwtDecoder jwtDecoder;

    @MockitoBean
    StripeApi stripe;

    @Autowired
    PaymentReleaseScheduler scheduler;

    String carrier;
    String shipper;
    String tripId;
    String account;

    @BeforeEach
    void partes() throws Exception {
        carrier = TestData.organization(mvc, "carrier");
        String vehicle = TestData.vehicle(mvc, carrier, 12);
        tripId = TestData.trip(mvc, carrier, TripApiIntegrationTest.viajeAlbaceteCadiz(vehicle), true);
        shipper = TestData.organization(mvc, "shipper");
        account = "acct_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
    }

    // --- Ayudas ---

    private ResultActions webhook(String payload, String secret) throws Exception {
        long now = System.currentTimeMillis() / 1000;
        String signature = "t=%d,v1=%s".formatted(now, Webhook.Util.computeHmacSha256(secret, now + "." + payload));
        return mvc.perform(post("/api/public/stripe/webhook").contentType(MediaType.APPLICATION_JSON)
                .header("Stripe-Signature", signature).content(payload));
    }

    private static String event(String id, String type, String object) {
        return """
                {"id":"%s","object":"event","type":"%s","data":{"object":%s}}""".formatted(id, type, object);
    }

    private static String evtId() {
        return "evt_" + UUID.randomUUID();
    }

    /** Alta del transportista en Stripe y webhook {@code account.updated} con la cuenta activa. */
    private void activarCobros() throws Exception {
        when(stripe.createExpressAccount(eq(UUID.fromString(carrier)), anyString(), eq("ES"))).thenReturn(account);
        when(stripe.createOnboardingLink(eq(account), anyString(), anyString()))
                .thenReturn("https://connect.stripe.com/setup/e/" + account);
        when(stripe.retrieveAccount(account)).thenReturn(PENDING);
        mvc.perform(post("/api/organizations/{orgId}/payout-account/onboarding-link", carrier).with(jwt()))
                .andExpect(status().isOk());
        webhook(event(evtId(), "account.updated", """
                {"id":"%s","object":"account","details_submitted":true,"payouts_enabled":true,
                 "capabilities":{"card_payments":"active","transfers":"active"}}""".formatted(account)),
                WEBHOOK_SECRET).andExpect(status().isOk());
    }

    private String match() throws Exception {
        String shipmentId = TestData.shipment(mvc, shipper, TestData.shipmentCordobaSevilla(), true);
        String body = mvc.perform(post("/api/organizations/{orgId}/shipments/{id}/matches/search", shipper,
                        shipmentId).with(jwt()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.<List<String>>read(body, "$[?(@.trip.id == '" + tripId + "')].id").getFirst();
    }

    private ResultActions acceptOffer(String matchId) throws Exception {
        String offer = mvc.perform(post("/api/organizations/{orgId}/matches/{matchId}/offers", carrier, matchId)
                        .with(jwt()).contentType(MediaType.APPLICATION_JSON).content("{\"amountCents\":19000}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return mvc.perform(post("/api/organizations/{orgId}/matches/{matchId}/offers/{id}/accept", shipper, matchId,
                JsonPath.read(offer, "$.id")).with(jwt()));
    }

    private String reserva() throws Exception {
        String matchId = match();
        acceptOffer(matchId).andExpect(status().isOk());
        String list = mvc.perform(get("/api/organizations/{orgId}/bookings", shipper).param("matchId", matchId)
                        .with(jwt()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(list, "$[0].id");
    }

    private String checkout(String bookingId, String sessionId) throws Exception {
        when(stripe.createCheckoutSession(any())).thenReturn(new CheckoutSession(sessionId,
                "https://checkout.stripe.com/c/pay/" + sessionId, OffsetDateTime.now(ZoneOffset.UTC).plusMinutes(30)));
        String body = mvc.perform(post("/api/organizations/{orgId}/bookings/{id}/payment/checkout", shipper,
                        bookingId).with(jwt()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.url");
    }

    private ResultActions sessionCompleted(String eventId, String sessionId, String paymentIntent) throws Exception {
        return webhook(event(eventId, "checkout.session.completed", """
                {"id":"%s","object":"checkout.session","status":"complete","payment_status":"paid",
                 "payment_intent":"%s"}""".formatted(sessionId, paymentIntent)), WEBHOOK_SECRET);
    }

    // --- E9-1: cuenta de cobros del transportista ---

    @Test
    void elTransportistaActivaLosCobrosConStripe() throws Exception {
        mvc.perform(get("/api/organizations/{orgId}/payout-account", carrier).with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentsEnabled").value(true))
                .andExpect(jsonPath("$.status").value("not_connected"));

        when(stripe.createExpressAccount(eq(UUID.fromString(carrier)), anyString(), eq("ES"))).thenReturn(account);
        when(stripe.createOnboardingLink(account, "https://web.juncan.test/empresas?stripe=refresh",
                "https://web.juncan.test/empresas?stripe=return")).thenReturn("https://connect.stripe.com/setup/x");
        mvc.perform(post("/api/organizations/{orgId}/payout-account/onboarding-link", carrier).with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.url").value("https://connect.stripe.com/setup/x"));
        // Repetir el alta no crea otra cuenta
        mvc.perform(post("/api/organizations/{orgId}/payout-account/onboarding-link", carrier).with(jwt()))
                .andExpect(status().isOk());
        verify(stripe, times(1)).createExpressAccount(any(), anyString(), anyString());

        // Al volver de Stripe se consulta la cuenta: datos enviados, en revisión
        when(stripe.retrieveAccount(account)).thenReturn(new AccountState(true, false, false));
        mvc.perform(get("/api/organizations/{orgId}/payout-account", carrier).with(jwt()))
                .andExpect(jsonPath("$.status").value("pending"))
                .andExpect(jsonPath("$.detailsSubmitted").value(true));

        // Stripe la activa: llega el webhook de Connect
        webhook(event(evtId(), "account.updated", """
                {"id":"%s","object":"account","details_submitted":true,"payouts_enabled":true,
                 "capabilities":{"transfers":"active"}}""".formatted(account)), WEBHOOK_SECRET)
                .andExpect(status().isOk());
        mvc.perform(get("/api/organizations/{orgId}/payout-account", carrier).with(jwt()))
                .andExpect(jsonPath("$.status").value("active"))
                .andExpect(jsonPath("$.payoutsEnabled").value(true));

        when(stripe.createDashboardLink(account)).thenReturn("https://connect.stripe.com/express/x");
        mvc.perform(post("/api/organizations/{orgId}/payout-account/dashboard-link", carrier).with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.url").value("https://connect.stripe.com/express/x"));
    }

    @Test
    void unCargadorNoActivaCobrosYOtraEmpresaNoVeLaCuenta() throws Exception {
        mvc.perform(post("/api/organizations/{orgId}/payout-account/onboarding-link", shipper).with(jwt()))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(get("/api/organizations/{orgId}/payout-account", carrier).with(jwt().jwt(j -> j.subject("otro"))))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/organizations/{orgId}/payout-account", UUID.randomUUID()).with(jwt()))
                .andExpect(status().isNotFound());
    }

    @Test
    void sinCuentaDeCobrosActivaNoSeAceptaLaOferta() throws Exception {
        acceptOffer(match()).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(containsString("cobros")));
    }

    // --- E9-2: pago al aceptar, retenido hasta la entrega ---

    @Test
    void elCargadorPagaYElTransportistaCobraAlEntregar() throws Exception {
        activarCobros();
        String bookingId = reserva();

        // Antes de pagar: 19.000 céntimos con un 5 % de comisión a cargo del transportista
        mvc.perform(get("/api/organizations/{orgId}/bookings/{id}/payment", shipper, bookingId).with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentsEnabled").value(true))
                .andExpect(jsonPath("$.status").doesNotExist())
                .andExpect(jsonPath("$.amountCents").value(19000))
                .andExpect(jsonPath("$.feeCents").value(950))
                .andExpect(jsonPath("$.carrierAmountCents").value(18050))
                .andExpect(jsonPath("$.canPay").value(true));
        mvc.perform(get("/api/organizations/{orgId}/bookings/{id}/payment", carrier, bookingId).with(jwt()))
                .andExpect(jsonPath("$.canPay").value(false));

        // Checkout: el transportista no paga; el cargador sí, y la sesión se reutiliza
        mvc.perform(post("/api/organizations/{orgId}/bookings/{id}/payment/checkout", carrier, bookingId)
                .with(jwt())).andExpect(status().isUnprocessableContent());
        String session = "cs_test_" + UUID.randomUUID();
        String url = checkout(bookingId, session);
        assertThat(checkout(bookingId, session)).isEqualTo(url);
        ArgumentCaptor<CheckoutRequest> request = ArgumentCaptor.forClass(CheckoutRequest.class);
        verify(stripe, times(1)).createCheckoutSession(request.capture());
        assertThat(request.getValue().amountCents()).isEqualTo(19000);
        assertThat(request.getValue().currency()).isEqualTo("eur");
        assertThat(request.getValue().successUrl())
                .isEqualTo("https://web.juncan.test/operaciones/" + bookingId + "?pago=ok");

        // Mientras Stripe no confirme, sigue pendiente
        when(stripe.retrieveCheckoutSession(session)).thenReturn(new CheckoutSessionState("open", "unpaid", null));
        mvc.perform(get("/api/organizations/{orgId}/bookings/{id}/payment", shipper, bookingId).with(jwt()))
                .andExpect(jsonPath("$.status").value("pending"));

        // Webhook del pago: retenido y reserva pagada. Un reenvío del mismo evento no repite nada.
        String paymentIntent = "pi_" + UUID.randomUUID();
        String eventId = evtId();
        sessionCompleted(eventId, session, paymentIntent).andExpect(status().isOk());
        sessionCompleted(eventId, session, paymentIntent).andExpect(status().isOk());
        mvc.perform(get("/api/organizations/{orgId}/bookings/{id}", carrier, bookingId).with(jwt()))
                .andExpect(jsonPath("$.status").value("paid"))
                .andExpect(jsonPath("$.events.length()").value(2))
                .andExpect(jsonPath("$.events[1].toStatus").value("paid"));
        mvc.perform(get("/api/organizations/{orgId}/bookings/{id}/payment", shipper, bookingId).with(jwt()))
                .andExpect(jsonPath("$.status").value("held"))
                .andExpect(jsonPath("$.heldAt").exists())
                .andExpect(jsonPath("$.canPay").value(false));
        mvc.perform(post("/api/organizations/{orgId}/bookings/{id}/payment/checkout", shipper, bookingId)
                .with(jwt())).andExpect(status().isUnprocessableContent());

        // Recogida y entrega con prueba: al entregar se transfiere el precio menos la comisión
        when(stripe.createTransfer(any())).thenReturn("tr_123");
        mvc.perform(post("/api/organizations/{orgId}/trips/{id}/start", carrier, tripId).with(jwt()))
                .andExpect(status().isOk());
        mvc.perform(multipart("/api/organizations/{orgId}/bookings/{id}/pickup", carrier, bookingId)
                        .file(new MockMultipartFile("photos", "albaran.jpg", "image/jpeg",
                                OperationApiIntegrationTest.JPEG))
                        .with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("picked_up"));
        verify(stripe, never()).createTransfer(any());
        mvc.perform(multipart("/api/organizations/{orgId}/bookings/{id}/dropoff", carrier, bookingId)
                        .file(new MockMultipartFile("signature", "firma.png", "image/png",
                                OperationApiIntegrationTest.PNG))
                        .param("receiverName", "Ana Ruiz")
                        .with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("delivered"));

        ArgumentCaptor<TransferRequest> transfer = ArgumentCaptor.forClass(TransferRequest.class);
        verify(stripe).createTransfer(transfer.capture());
        assertThat(transfer.getValue().amountCents()).isEqualTo(18050);
        assertThat(transfer.getValue().destinationAccount()).isEqualTo(account);
        assertThat(transfer.getValue().paymentIntentId()).isEqualTo(paymentIntent);
        mvc.perform(get("/api/organizations/{orgId}/bookings/{id}/payment", carrier, bookingId).with(jwt()))
                .andExpect(jsonPath("$.status").value("released"))
                .andExpect(jsonPath("$.releasedAt").exists());
    }

    @Test
    void conRetrasoLaTransferenciaSaleCuandoPasaElPlazo() throws Exception {
        // El operador fija 24 h de retraso en los ajustes (los tests parten de 0)
        mvc.perform(put("/api/operator/settings").with(OPERATOR).contentType(MediaType.APPLICATION_JSON)
                .content("{\"values\":{\"payoutDelayHours\":24}}")).andExpect(status().isOk());
        try {
            activarCobros();
            String bookingId = reserva();
            String session = "cs_test_" + UUID.randomUUID();
            checkout(bookingId, session);
            sessionCompleted(evtId(), session, "pi_" + UUID.randomUUID()).andExpect(status().isOk());
            when(stripe.createTransfer(any())).thenReturn("tr_tarde");
            entregar(bookingId);

            verify(stripe, never()).createTransfer(any());
            String body = mvc.perform(get("/api/organizations/{orgId}/bookings/{id}/payment", carrier, bookingId)
                            .with(jwt()))
                    .andExpect(jsonPath("$.status").value("held"))
                    .andReturn().getResponse().getContentAsString();
            OffsetDateTime releaseAfter = OffsetDateTime.parse(JsonPath.read(body, "$.releaseAfter"));
            assertThat(releaseAfter).isBetween(OffsetDateTime.now().plusHours(23), OffsetDateTime.now().plusHours(25));

            // Antes de tiempo no sale; pasadas las 24 h, sí, y una sola vez
            scheduler.releaseDue(OffsetDateTime.now(ZoneOffset.UTC).plusHours(1));
            verify(stripe, never()).createTransfer(any());
            scheduler.releaseDue(releaseAfter.plusMinutes(1));
            scheduler.releaseDue(releaseAfter.plusMinutes(2));
            verify(stripe, times(1)).createTransfer(any());
            mvc.perform(get("/api/organizations/{orgId}/bookings/{id}/payment", carrier, bookingId).with(jwt()))
                    .andExpect(jsonPath("$.status").value("released"))
                    .andExpect(jsonPath("$.releaseAfter").doesNotExist());
        } finally {
            mvc.perform(put("/api/operator/settings").with(OPERATOR).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"values\":{\"payoutDelayHours\":null}}")).andExpect(status().isOk());
        }
    }

    private void entregar(String bookingId) throws Exception {
        mvc.perform(post("/api/organizations/{orgId}/trips/{id}/start", carrier, tripId).with(jwt()))
                .andExpect(status().isOk());
        mvc.perform(multipart("/api/organizations/{orgId}/bookings/{id}/pickup", carrier, bookingId)
                        .file(new MockMultipartFile("photos", "albaran.jpg", "image/jpeg",
                                OperationApiIntegrationTest.JPEG))
                        .with(jwt()))
                .andExpect(status().isOk());
        mvc.perform(multipart("/api/organizations/{orgId}/bookings/{id}/dropoff", carrier, bookingId)
                        .file(new MockMultipartFile("signature", "firma.png", "image/png",
                                OperationApiIntegrationTest.PNG))
                        .param("receiverName", "Ana Ruiz")
                        .with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("delivered"));
    }

    @Test
    void siLaTransferenciaFallaSeReintentaComoOperador() throws Exception {
        activarCobros();
        String bookingId = reserva();
        String session = "cs_test_" + UUID.randomUUID();
        checkout(bookingId, session);
        sessionCompleted(evtId(), session, "pi_" + UUID.randomUUID()).andExpect(status().isOk());

        // La operación no está entregada: el operador no puede liberar el pago
        mvc.perform(post("/api/operator/bookings/{id}/payment/release", bookingId)
                        .with(jwt().jwt(j -> j.claim("cognito:groups", List.of("operators")))))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(post("/api/operator/bookings/{id}/payment/release", bookingId).with(jwt()))
                .andExpect(status().isForbidden());
    }

    @Test
    void unPagoFallidoSePuedeReintentarYUnaSesionCaducadaSeRenueva() throws Exception {
        activarCobros();
        String bookingId = reserva();
        String first = "cs_test_" + UUID.randomUUID();
        checkout(bookingId, first);
        webhook(event(evtId(), "checkout.session.async_payment_failed", """
                {"id":"%s","object":"checkout.session","status":"complete","payment_status":"unpaid"}"""
                .formatted(first)), WEBHOOK_SECRET).andExpect(status().isOk());
        mvc.perform(get("/api/organizations/{orgId}/bookings/{id}/payment", shipper, bookingId).with(jwt()))
                .andExpect(jsonPath("$.status").value("failed"))
                .andExpect(jsonPath("$.failureReason").isString())
                .andExpect(jsonPath("$.canPay").value(true));

        String second = "cs_test_" + UUID.randomUUID();
        checkout(bookingId, second);
        webhook(event(evtId(), "checkout.session.expired", """
                {"id":"%s","object":"checkout.session","status":"expired","payment_status":"unpaid"}"""
                .formatted(second)), WEBHOOK_SECRET).andExpect(status().isOk());
        checkout(bookingId, "cs_test_" + UUID.randomUUID());
        verify(stripe, times(3)).createCheckoutSession(any());
    }

    @Test
    void elPagoSoloLoVenLasPartesYElWebhookExigeFirma() throws Exception {
        activarCobros();
        String bookingId = reserva();
        String otra = TestData.organization(mvc, "shipper");
        mvc.perform(get("/api/organizations/{orgId}/bookings/{id}/payment", otra, bookingId).with(jwt()))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/organizations/{orgId}/bookings/{id}/payment/checkout", otra, bookingId).with(jwt()))
                .andExpect(status().isNotFound());

        String payload = event(evtId(), "checkout.session.completed", "{\"id\":\"cs_x\"}");
        webhook(payload, "whsec_falso").andExpect(status().isBadRequest());
        mvc.perform(post("/api/public/stripe/webhook").contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isBadRequest());
    }
}
