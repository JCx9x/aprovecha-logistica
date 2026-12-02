package logistica.juncan;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import logistica.juncan.bookings.BookingStatus;
import logistica.juncan.bookings.BookingStatusChanged;
import logistica.juncan.bookings.TrackingPurgeScheduler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Operación de una reserva: recogida y entrega con prueba (E11-3) y seguimiento GPS (E11-1, E11-2). */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@RecordApplicationEvents
class OperationApiIntegrationTest {

    static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x01, 0x02, (byte) 0xFF, (byte) 0xD9};
    static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};

    @Autowired
    MockMvc mvc;

    @MockitoBean
    JwtDecoder jwtDecoder;

    @Autowired
    ApplicationEvents applicationEvents;

    @Autowired
    TrackingPurgeScheduler purgeScheduler;

    @Autowired
    JdbcTemplate jdbc;

    static final RequestPostProcessor OPERATOR = jwt().jwt(j -> j.claim("cognito:groups", List.of("operators")));

    String carrier;
    String shipper;
    String tripId;
    String shipmentId;
    String bookingId;

    @BeforeEach
    void reserva() throws Exception {
        carrier = TestData.organization(mvc, "carrier");
        String vehicle = TestData.vehicle(mvc, carrier, 12);
        tripId = TestData.trip(mvc, carrier, TripApiIntegrationTest.viajeAlbaceteCadiz(vehicle), true);
        shipper = TestData.organization(mvc, "shipper");
        shipmentId = TestData.shipment(mvc, shipper, TestData.shipmentCordobaSevilla(), true);

        String matches = mvc.perform(post("/api/organizations/{orgId}/shipments/{id}/matches/search", shipper,
                        shipmentId).with(jwt()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String matchId = JsonPath.<List<String>>read(matches, "$[?(@.trip.id == '" + tripId + "')].id").getFirst();
        String offer = mvc.perform(post("/api/organizations/{orgId}/matches/{matchId}/offers", carrier, matchId)
                        .with(jwt()).contentType(MediaType.APPLICATION_JSON).content("{\"amountCents\":19000}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        mvc.perform(post("/api/organizations/{orgId}/matches/{matchId}/offers/{id}/accept", shipper, matchId,
                JsonPath.read(offer, "$.id")).with(jwt())).andExpect(status().isOk());
        String bookings = mvc.perform(get("/api/organizations/{orgId}/bookings", carrier).param("matchId", matchId)
                        .with(jwt()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        bookingId = JsonPath.read(bookings, "$[0].id");
    }

    private void startTrip() throws Exception {
        mvc.perform(post("/api/organizations/{orgId}/trips/{id}/start", carrier, tripId).with(jwt()))
                .andExpect(status().isOk());
    }

    private MockMultipartHttpServletRequestBuilder proof(String orgId, String stage) {
        return multipart("/api/organizations/{orgId}/bookings/{id}/" + stage, orgId, bookingId);
    }

    private static MockMultipartFile photo() {
        return new MockMultipartFile("photos", "albaran.jpg", "image/jpeg", JPEG);
    }

    private static MockMultipartFile signature() {
        return new MockMultipartFile("signature", "firma.png", "image/png", PNG);
    }

    private ResultActions pings(String orgId, Instant at) throws Exception {
        return mvc.perform(post("/api/organizations/{orgId}/tracking/pings", orgId).with(jwt())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"pings":[{"recordedAt":"%s","location":{"lat":37.70,"lon":-5.10},"speedKmh":82.5,"accuracyM":8.0},
                                  {"recordedAt":"%s","location":{"lat":37.60,"lon":-5.30},"speedKmh":80.0,"accuracyM":6.5}]}
                        """.formatted(at, at.plusSeconds(30))));
    }

    @Test
    void recogidaSeguimientoYEntrega() throws Exception {
        startTrip();

        // Recogida con foto y consentimiento de seguimiento
        String afterPickup = mvc.perform(proof(carrier, "pickup").file(photo()).param("remarks", "Dos palés con film roto")
                        .param("lat", "37.8882").param("lon", "-4.7794").param("trackingConsent", "true").with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("picked_up"))
                .andExpect(jsonPath("$.pickup.arrivedAt").exists())
                .andExpect(jsonPath("$.events[1].fromStatus").value("confirmed"))
                .andExpect(jsonPath("$.events[1].toStatus").value("picked_up"))
                .andExpect(jsonPath("$.proofs.length()").value(1))
                .andExpect(jsonPath("$.proofs[0].stage").value("pickup"))
                .andExpect(jsonPath("$.proofs[0].photoCount").value(1))
                .andExpect(jsonPath("$.proofs[0].hasSignature").value(false))
                .andExpect(jsonPath("$.proofs[0].remarks").value("Dos palés con film roto"))
                .andExpect(jsonPath("$.proofs[0].location.lat").value(37.8882))
                .andReturn().getResponse().getContentAsString();
        String pickupProof = JsonPath.read(afterPickup, "$.proofs[0].id");

        // El cargador descarga la foto
        mvc.perform(get("/api/organizations/{orgId}/bookings/{id}/proofs/{proof}/photos/0", shipper, bookingId,
                        pickupProof).with(jwt()))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/jpeg"))
                .andExpect(content().bytes(JPEG));
        mvc.perform(get("/api/organizations/{orgId}/bookings/{id}/proofs/{proof}/photos/1", shipper, bookingId,
                        pickupProof).with(jwt()))
                .andExpect(status().isNotFound());

        // El conductor tiene una sesión activa y manda posiciones (repetidas e imposibles se ignoran)
        mvc.perform(get("/api/organizations/{orgId}/tracking/sessions", carrier).with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.bookingId == '" + bookingId + "')]").exists());
        // Un segundo después del inicio de la sesión: las anteriores se ignoran
        Instant now = Instant.now().plusSeconds(1).truncatedTo(ChronoUnit.SECONDS);
        pings(carrier, now).andExpect(status().isOk())
                .andExpect(jsonPath("$.sessions").value(1))
                .andExpect(jsonPath("$.accepted").value(2));
        pings(carrier, now).andExpect(jsonPath("$.accepted").value(0));
        pings(carrier, now.minus(1, ChronoUnit.DAYS)).andExpect(jsonPath("$.accepted").value(0));

        // El cargador ve la última posición
        mvc.perform(get("/api/organizations/{orgId}/bookings/{id}/tracking", shipper, bookingId).with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("active"))
                .andExpect(jsonPath("$.startedAt").exists())
                .andExpect(jsonPath("$.lastPosition.location.lat").value(37.60))
                .andExpect(jsonPath("$.lastPosition.location.lon").value(-5.30))
                .andExpect(jsonPath("$.lastPosition.speedKmh").value(80.0));

        // La entrega exige firma y nombre de quien recibe
        mvc.perform(proof(carrier, "dropoff").file(photo()).with(jwt()))
                .andExpect(status().isUnprocessableContent());
        String delivered = mvc.perform(proof(carrier, "dropoff").file(signature()).param("receiverName", "Ana Ruiz")
                        .with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("delivered"))
                .andExpect(jsonPath("$.dropoff.arrivedAt").exists())
                .andExpect(jsonPath("$.proofs.length()").value(2))
                .andExpect(jsonPath("$.proofs[1].stage").value("dropoff"))
                .andExpect(jsonPath("$.proofs[1].receiverName").value("Ana Ruiz"))
                .andExpect(jsonPath("$.proofs[1].hasSignature").value(true))
                .andReturn().getResponse().getContentAsString();
        String dropoffProof = JsonPath.read(delivered, "$.proofs[1].id");
        mvc.perform(get("/api/organizations/{orgId}/bookings/{id}/proofs/{proof}/signature", shipper, bookingId,
                        dropoffProof).with(jwt()))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"))
                .andExpect(content().bytes(PNG));

        // Cada cambio de estado se publica para otros módulos (el cobro escucha la entrega)
        assertThat(applicationEvents.stream(BookingStatusChanged.class)
                .filter(e -> e.bookingId().toString().equals(bookingId)).map(BookingStatusChanged::to))
                .containsExactly(BookingStatus.PICKED_UP, BookingStatus.DELIVERED);

        // Mercancía entregada, seguimiento cerrado y sin posición visible
        mvc.perform(get("/api/organizations/{orgId}/shipments/{id}", shipper, shipmentId).with(jwt()))
                .andExpect(jsonPath("$.status").value("delivered"));
        mvc.perform(get("/api/organizations/{orgId}/bookings/{id}/tracking", shipper, bookingId).with(jwt()))
                .andExpect(jsonPath("$.state").value("ended"))
                .andExpect(jsonPath("$.endedAt").exists())
                .andExpect(jsonPath("$.lastPosition").doesNotExist());
        pings(carrier, Instant.now()).andExpect(status().isUnprocessableContent());

        // No se entrega dos veces
        mvc.perform(proof(carrier, "dropoff").file(signature()).param("receiverName", "Ana Ruiz").with(jwt()))
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void reglasDeLaRecogida() throws Exception {
        // Viaje sin iniciar
        mvc.perform(proof(carrier, "pickup").file(photo()).with(jwt()))
                .andExpect(status().isUnprocessableContent());
        startTrip();
        // Entrega antes de recoger, recogida sin foto y fichero que no es imagen
        mvc.perform(proof(carrier, "dropoff").file(signature()).param("receiverName", "Ana").with(jwt()))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(proof(carrier, "pickup").with(jwt()))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(proof(carrier, "pickup")
                        .file(new MockMultipartFile("photos", "a.pdf", "application/pdf", new byte[] {1})).with(jwt()))
                .andExpect(status().isUnprocessableContent());
        // El cargador no registra la operación y una empresa ajena no ve la reserva
        mvc.perform(proof(shipper, "pickup").file(photo()).with(jwt()))
                .andExpect(status().isForbidden());
        String other = TestData.organization(mvc, "carrier");
        mvc.perform(proof(other, "pickup").file(photo()).with(jwt()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/organizations/{orgId}/bookings/{id}/tracking", other, bookingId).with(jwt()))
                .andExpect(status().isNotFound());

        // Sin consentimiento no hay seguimiento; se puede activar después y detener
        mvc.perform(proof(carrier, "pickup").file(photo()).with(jwt()))
                .andExpect(status().isOk());
        mvc.perform(get("/api/organizations/{orgId}/bookings/{id}/tracking", shipper, bookingId).with(jwt()))
                .andExpect(jsonPath("$.state").value("none"));
        String tracking = "/api/organizations/{orgId}/bookings/{id}/tracking";
        mvc.perform(post(tracking, carrier, bookingId).with(jwt()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"consent\":false}"))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(post(tracking, carrier, bookingId).with(jwt()).contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post(tracking, shipper, bookingId).with(jwt()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"consent\":true}"))
                .andExpect(status().isForbidden());
        mvc.perform(post(tracking, carrier, bookingId).with(jwt()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"consent\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("active"))
                .andExpect(jsonPath("$.lastPosition").doesNotExist());
        mvc.perform(post(tracking + "/stop", carrier, bookingId).with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("ended"));

        // Lote de posiciones vacío
        mvc.perform(post("/api/organizations/{orgId}/tracking/pings", carrier).with(jwt())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"pings\":[]}"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/organizations/{orgId}/bookings/{id}/proofs/{proof}/signature", carrier, bookingId,
                        UUID.randomUUID()).with(jwt()))
                .andExpect(status().isNotFound());
    }

    @Test
    void lasPosicionesSeBorranPasadoElPlazoYLaPruebaDeEntregaSeQueda() throws Exception {
        startTrip();
        mvc.perform(proof(carrier, "pickup").file(photo()).param("lat", "37.8882").param("lon", "-4.7794")
                        .param("trackingConsent", "true").with(jwt()))
                .andExpect(status().isOk());
        pings(carrier, Instant.now().plusSeconds(1).truncatedTo(ChronoUnit.SECONDS))
                .andExpect(jsonPath("$.accepted").value(2));
        mvc.perform(proof(carrier, "dropoff").file(signature()).param("receiverName", "Ana Ruiz")
                        .param("lat", "37.3891").param("lon", "-5.9845").with(jwt()))
                .andExpect(status().isOk());
        UUID session = jdbc.queryForObject("select id from tracking_sessions where booking_id = ?", UUID.class,
                UUID.fromString(bookingId));
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);

        // Con el plazo por defecto (30 días) no se borra nada antes de tiempo
        purgeScheduler.purgeDue(now.plusDays(3));
        assertThat(pingCount(session)).isEqualTo(2);
        assertThat(purgedAt(session)).isNull();

        // El operador acorta el plazo a 2 días: vale también para las sesiones ya cerradas
        mvc.perform(put("/api/operator/settings").with(OPERATOR).contentType(MediaType.APPLICATION_JSON)
                .content("{\"values\":{\"trackingRetentionDays\":2}}")).andExpect(status().isOk());
        try {
            purgeScheduler.purgeDue(now.plusDays(1));
            assertThat(pingCount(session)).isEqualTo(2);
            purgeScheduler.purgeDue(now.plusDays(3));
            assertThat(pingCount(session)).isZero();
            assertThat(purgedAt(session)).isNotNull();
        } finally {
            mvc.perform(put("/api/operator/settings").with(OPERATOR).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"values\":{\"trackingRetentionDays\":null}}")).andExpect(status().isOk());
        }

        // La sesión queda como registro y las pruebas de recogida y entrega, con su ubicación, siguen
        mvc.perform(get("/api/organizations/{orgId}/bookings/{id}/tracking", shipper, bookingId).with(jwt()))
                .andExpect(jsonPath("$.state").value("ended"))
                .andExpect(jsonPath("$.lastPosition").doesNotExist());
        mvc.perform(get("/api/organizations/{orgId}/bookings/{id}", shipper, bookingId).with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.proofs.length()").value(2))
                .andExpect(jsonPath("$.proofs[0].location.lat").value(37.8882))
                .andExpect(jsonPath("$.proofs[1].location.lat").value(37.3891))
                .andExpect(jsonPath("$.proofs[1].receiverName").value("Ana Ruiz"));
    }

    @Test
    void elPlazoDeConservacionTieneUnRango() throws Exception {
        mvc.perform(put("/api/operator/settings").with(OPERATOR).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"values\":{\"trackingRetentionDays\":0}}"))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(put("/api/operator/settings").with(OPERATOR).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"values\":{\"trackingRetentionDays\":1.5}}"))
                .andExpect(status().isUnprocessableContent());
    }

    private int pingCount(UUID session) {
        return jdbc.queryForObject("select count(*) from location_pings where session_id = ?", Integer.class, session);
    }

    private OffsetDateTime purgedAt(UUID session) {
        return jdbc.queryForObject("select purged_at from tracking_sessions where id = ?", OffsetDateTime.class,
                session);
    }

    @Test
    void pruebasRegistradasSinConexionSeReenvianSinDuplicarse() throws Exception {
        startTrip();
        String pickupId = UUID.randomUUID().toString();
        Instant pickedUpAt = Instant.now().minus(2, ChronoUnit.HOURS).truncatedTo(ChronoUnit.SECONDS);

        // La app registra la recogida sin cobertura y la envía más tarde con la hora del móvil
        String picked = mvc.perform(proof(carrier, "pickup").file(photo()).param("clientRequestId", pickupId)
                        .param("recordedAt", pickedUpAt.toString()).param("trackingConsent", "true").with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("picked_up"))
                .andExpect(jsonPath("$.proofs.length()").value(1))
                .andReturn().getResponse().getContentAsString();
        assertThat(Instant.parse(JsonPath.read(picked, "$.pickup.arrivedAt"))).isEqualTo(pickedUpAt);
        assertThat(Instant.parse(JsonPath.read(picked, "$.proofs[0].recordedAt"))).isEqualTo(pickedUpAt);
        // createdAt lo pone la base de datos: se ve al volver a leer la reserva
        String reread = mvc.perform(get("/api/organizations/{orgId}/bookings/{id}", shipper, bookingId).with(jwt()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(Instant.parse(JsonPath.read(reread, "$.proofs[0].createdAt"))).isAfter(pickedUpAt);

        // Se cortó la respuesta y la app reenvía la misma prueba: no se duplica nada
        mvc.perform(proof(carrier, "pickup").file(photo()).param("clientRequestId", pickupId)
                        .param("recordedAt", pickedUpAt.toString()).param("trackingConsent", "true").with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("picked_up"))
                .andExpect(jsonPath("$.proofs.length()").value(1));

        // La entrega, igual; una hora del móvil adelantada se toma como la del servidor
        String dropoffId = UUID.randomUUID().toString();
        for (int i = 0; i < 2; i++) {
            mvc.perform(proof(carrier, "dropoff").file(signature()).param("receiverName", "Ana Ruiz")
                            .param("clientRequestId", dropoffId)
                            .param("recordedAt", Instant.now().plus(1, ChronoUnit.HOURS).toString()).with(jwt()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("delivered"))
                    .andExpect(jsonPath("$.proofs.length()").value(2));
        }
        String booking = mvc.perform(get("/api/organizations/{orgId}/bookings/{id}", shipper, bookingId).with(jwt()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(Instant.parse(JsonPath.read(booking, "$.proofs[1].recordedAt"))).isBefore(Instant.now());
        assertThat(applicationEvents.stream(BookingStatusChanged.class)
                .filter(e -> e.bookingId().toString().equals(bookingId)).map(BookingStatusChanged::to))
                .containsExactly(BookingStatus.PICKED_UP, BookingStatus.DELIVERED);

        // El mismo identificador no vale para otra etapa, y una entrega nueva sin él sigue rechazándose
        mvc.perform(proof(carrier, "dropoff").file(signature()).param("receiverName", "Ana Ruiz")
                        .param("clientRequestId", pickupId).with(jwt()))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(proof(carrier, "dropoff").file(signature()).param("receiverName", "Ana Ruiz").with(jwt()))
                .andExpect(status().isUnprocessableContent());
    }
}
