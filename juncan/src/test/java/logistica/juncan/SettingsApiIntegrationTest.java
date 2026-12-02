package logistica.juncan;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Ajustes de la plataforma que el operador cambia en caliente desde el backoffice. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class SettingsApiIntegrationTest {

    static final RequestPostProcessor OPERATOR = jwt().jwt(j -> j.claim("cognito:groups", List.of("operators")));
    static final String ALL_DEFAULTS = """
            {"values":{"bookingFeePercent":null,"cancellationFreeHours":null,"cancellationLateFeePercent":null,
             "payoutDelayHours":null,"pricingCostPerKmCents":null,"pricingMarginPercent":null,
             "pricingMinimumCents":null,"trackingRetentionDays":null}}""";

    @Autowired
    MockMvc mvc;

    @MockitoBean
    JwtDecoder jwtDecoder;

    /** Los ajustes viven en la base de datos compartida por los tests: se dejan como estaban. */
    @AfterEach
    void valoresPorDefecto() throws Exception {
        update(ALL_DEFAULTS).andExpect(status().isOk());
    }

    private ResultActions update(String body) throws Exception {
        return mvc.perform(put("/api/operator/settings").with(OPERATOR).contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    @Test
    void soloElOperadorVeYCambiaLosAjustes() throws Exception {
        mvc.perform(get("/api/operator/settings").with(jwt())).andExpect(status().isForbidden());
        mvc.perform(put("/api/operator/settings").with(jwt()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"values\":{\"bookingFeePercent\":7}}")).andExpect(status().isForbidden());
    }

    @Test
    void sinCambiosValenLasPropiedadesYElOperadorLosCambia() throws Exception {
        mvc.perform(get("/api/operator/settings").with(OPERATOR))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.settings.length()").value(8))
                .andExpect(jsonPath("$.settings[?(@.key == 'trackingRetentionDays')].value").value(30))
                .andExpect(jsonPath("$.settings[?(@.key == 'bookingFeePercent')].value").value(5))
                .andExpect(jsonPath("$.settings[?(@.key == 'payoutDelayHours')].value").value(24))
                .andExpect(jsonPath("$.settings[?(@.key == 'pricingCostPerKmCents')].value").value(179))
                .andExpect(jsonPath("$.settings[?(@.key == 'pricingMinimumCents' && @.updatedAt == null)]")
                        .isNotEmpty());

        update("{\"values\":{\"bookingFeePercent\":6.5,\"cancellationFreeHours\":48,\"pricingMarginPercent\":12}}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.settings[?(@.key == 'bookingFeePercent')].value").value(6.5))
                .andExpect(jsonPath("$.settings[?(@.key == 'bookingFeePercent')].defaultValue").value(5))
                .andExpect(jsonPath("$.settings[?(@.key == 'cancellationFreeHours')].value").value(48))
                .andExpect(jsonPath("$.settings[?(@.key == 'pricingMarginPercent')].updatedAt").isNotEmpty());

        // null vuelve al valor de las propiedades
        update("{\"values\":{\"bookingFeePercent\":null}}")
                .andExpect(jsonPath("$.settings[?(@.key == 'bookingFeePercent')].value").value(5))
                .andExpect(jsonPath("$.settings[?(@.key == 'cancellationFreeHours')].value").value(48));
    }

    @Test
    void valoresFueraDeRangoNoSeGuardanNiEnParte() throws Exception {
        update("{\"values\":{\"pricingMarginPercent\":15,\"cancellationLateFeePercent\":120}}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(containsString("penalización")));
        update("{\"values\":{\"payoutDelayHours\":1.5}}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(containsString("entero")));
        update("{\"values\":{\"bookingFeePercent\":5.555}}").andExpect(status().isUnprocessableContent());
        update("{\"values\":{\"otraCosa\":1}}").andExpect(status().isUnprocessableContent());
        update("{\"values\":{}}").andExpect(status().isBadRequest());

        mvc.perform(get("/api/operator/settings").with(OPERATOR))
                .andExpect(jsonPath("$.settings[?(@.key == 'pricingMarginPercent')].value").value(10));
    }

    @Test
    void elPrecioRecomendadoUsaLosAjustesVigentes() throws Exception {
        String carrier = TestData.organization(mvc, "carrier");
        String tripId = TestData.trip(mvc, carrier,
                TripApiIntegrationTest.viajeAlbaceteCadiz(TestData.vehicle(mvc, carrier, 12)), true);
        String shipper = TestData.organization(mvc, "shipper");
        String shipmentId = TestData.shipment(mvc, shipper, TestData.shipmentCordobaSevilla(), true);
        String body = mvc.perform(post("/api/organizations/{orgId}/shipments/{id}/matches/search", shipper,
                        shipmentId).with(jwt()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String matchId = JsonPath.<List<String>>read(body, "$[?(@.trip.id == '" + tripId + "')].id").getFirst();
        String path = "/api/organizations/{orgId}/matches/{matchId}/price-estimate";
        String first = JsonPath.read(mvc.perform(get(path, shipper, matchId).with(jwt())).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(), "$.id");

        // Con un mínimo de 900 €, el precio recomendado es el mínimo y se recalcula
        update("{\"values\":{\"pricingMinimumCents\":90000}}").andExpect(status().isOk());
        mvc.perform(get(path, shipper, matchId).with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(org.hamcrest.Matchers.not(first)))
                .andExpect(jsonPath("$.recommendedCents").value(90000))
                .andExpect(jsonPath("$.floorApplied").value(true));
    }
}
