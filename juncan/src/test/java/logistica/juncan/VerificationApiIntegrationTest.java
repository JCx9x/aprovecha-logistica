package logistica.juncan;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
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
import org.springframework.mock.web.MockMultipartFile;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class VerificationApiIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @MockitoBean
    JwtDecoder jwtDecoder;

    @Test
    void empresaSubeDocumentosOperadorLosApruebaYSeVerifica() throws Exception {
        String orgId = TestData.organization(mvc, "carrier");
        String taxId = upload(orgId, "tax_id", "cif.pdf", "2027-12-31");
        String licence = upload(orgId, "transport_licence", "tarjeta.pdf", "2028-06-30");
        String insurance = upload(orgId, "goods_insurance", "seguro.pdf", "2028-06-30");
        var operator = jwt().jwt(j -> j.subject("operator-" + UUID.randomUUID())
                .claim("cognito:groups", List.of("operators")));

        mvc.perform(get("/api/operator/verification-documents").with(operator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + taxId + "')].legalName").exists());

        approve(operator, taxId);
        approve(operator, licence);
        approve(operator, insurance);

        mvc.perform(get("/api/organizations/{id}", orgId).with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verification").value("verified"));
        Integer auditEntries = jdbc.queryForObject("""
                select count(*) from audit_log
                where entity = 'verification_document'
                  and action in ('verification_document_uploaded', 'verification_document_approved')
                """, Integer.class);
        org.assertj.core.api.Assertions.assertThat(auditEntries).isGreaterThanOrEqualTo(6);
    }

    @Test
    void rechazoExigeMotivoYActualizaElEstadoDeLaEmpresa() throws Exception {
        String orgId = TestData.organization(mvc, "carrier");
        String documentId = upload(orgId, "tax_id", "cif.pdf", null);
        var operator = jwt().jwt(j -> j.subject("operator-" + UUID.randomUUID())
                .claim("cognito:groups", List.of("operators")));

        mvc.perform(post("/api/operator/verification-documents/{id}/reject", documentId).with(operator)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());

        mvc.perform(post("/api/operator/verification-documents/{id}/reject", documentId).with(operator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"El CIF no se lee\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("rejected"))
                .andExpect(jsonPath("$.rejectionReason").value("El CIF no se lee"));

        mvc.perform(get("/api/organizations/{id}", orgId).with(jwt()))
                .andExpect(jsonPath("$.verification").value("rejected"));
    }

    @Test
    void soloLaEmpresaYLosOperadoresPuedenVerLosDocumentos() throws Exception {
        String orgId = TestData.organization(mvc, "carrier");
        upload(orgId, "tax_id", "cif.pdf", null);
        var other = jwt().jwt(j -> j.subject("other-" + UUID.randomUUID()));
        mvc.perform(get("/api/organizations/{id}/verification-documents", orgId).with(other))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/operator/verification-documents").with(other))
                .andExpect(status().isForbidden());
    }

    @Test
    void validaTipoYFechaDelDocumento() throws Exception {
        String orgId = TestData.organization(mvc, "carrier");
        MockMultipartFile file = new MockMultipartFile("file", "cif.pdf", "application/pdf",
                "contenido".getBytes(StandardCharsets.UTF_8));

        mvc.perform(multipart("/api/organizations/{id}/verification-documents", orgId).file(file)
                        .param("docType", "otro").with(jwt()))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(multipart("/api/organizations/{id}/verification-documents", orgId).file(file)
                        .param("docType", "tax_id").param("expiresOn", "2020-01-01").with(jwt()))
                .andExpect(status().isUnprocessableContent());
    }

    private String upload(String orgId, String type, String filename, String expiresOn) throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", filename, "application/pdf",
                "contenido del documento".getBytes(StandardCharsets.UTF_8));
        var request = multipart("/api/organizations/{id}/verification-documents", orgId).file(file)
                .param("docType", type).with(jwt());
        if (expiresOn != null) request.param("expiresOn", expiresOn);
        String body = mvc.perform(request).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("pending"))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private void approve(org.springframework.test.web.servlet.request.RequestPostProcessor operator,
            String documentId) throws Exception {
        mvc.perform(post("/api/operator/verification-documents/{id}/approve", documentId).with(operator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("verified"));
    }
}
