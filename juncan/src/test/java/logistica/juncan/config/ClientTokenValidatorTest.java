package logistica.juncan.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

class ClientTokenValidatorTest {

    private final ClientTokenValidator validator = new ClientTokenValidator("cliente-web");

    private static Jwt.Builder token() {
        return Jwt.withTokenValue("t").header("alg", "RS256").subject("sub")
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60));
    }

    @Test
    void aceptaTokenDeIdDelCliente() {
        Jwt jwt = token().claim("token_use", "id").audience(List.of("cliente-web")).build();
        assertThat(validator.validate(jwt).hasErrors()).isFalse();
    }

    @Test
    void aceptaTokenDeAccesoDelCliente() {
        Jwt jwt = token().claim("token_use", "access").claim("client_id", "cliente-web").build();
        assertThat(validator.validate(jwt).hasErrors()).isFalse();
    }

    @Test
    void rechazaOtroClienteOTipo() {
        assertThat(validator.validate(token().claim("token_use", "id").audience(List.of("otro")).build())
                .hasErrors()).isTrue();
        assertThat(validator.validate(token().claim("token_use", "access").claim("client_id", "otro").build())
                .hasErrors()).isTrue();
        assertThat(validator.validate(token().claim("token_use", "refresh").audience(List.of("cliente-web")).build())
                .hasErrors()).isTrue();
    }

    @Test
    void aceptaTokenDeKeycloakPorAzpOAud() {
        assertThat(validator.validate(token().claim("azp", "cliente-web").audience(List.of("account")).build())
                .hasErrors()).isFalse();
        assertThat(validator.validate(token().audience(List.of("cliente-web")).build()).hasErrors()).isFalse();
    }

    @Test
    void rechazaTokenDeKeycloakDeOtroCliente() {
        assertThat(validator.validate(token().claim("azp", "otro").audience(List.of("account")).build())
                .hasErrors()).isTrue();
        assertThat(validator.validate(token().build()).hasErrors()).isTrue();
    }
}
