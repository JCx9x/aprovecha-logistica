package logistica.juncan;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.hamcrest.Matchers.startsWith;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class DriverInvitationApiIntegrationTest {
    @Autowired MockMvc mvc;
    @MockitoBean JwtDecoder jwtDecoder;

    @Test
    void propietarioCreaListaYRevocaInvitacion() throws Exception {
        String orgId = TestData.organization(mvc, "carrier");
        String body = mvc.perform(post("/api/organizations/{orgId}/driver-invitations", orgId).with(jwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"conductor@example.com\",\"expiresInHours\":24}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.inviteUrl").value(startsWith("juncan://invite/")))
                .andReturn().getResponse().getContentAsString();
        String invitationId = JsonPath.read(body, "$.id");
        mvc.perform(get("/api/organizations/{orgId}/driver-invitations", orgId).with(jwt()))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].token").doesNotExist());
        mvc.perform(post("/api/organizations/{orgId}/driver-invitations/{id}/revoke", orgId, invitationId).with(jwt()))
                .andExpect(status().isNoContent());
        mvc.perform(post("/api/organizations/{orgId}/driver-invitations/{id}/revoke", orgId, invitationId).with(jwt()))
                .andExpect(status().isUnprocessableEntity());
    }
}
