package logistica.juncan.config;

import java.util.List;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Comprueba que el JWT de Cognito es de nuestro cliente de aplicación. Cognito emite dos tokens:
 * el de ID ({@code token_use = id}, cliente en {@code aud}) y el de acceso
 * ({@code token_use = access}, cliente en {@code client_id}). Se aceptan los dos; la web envía el de
 * ID porque es el que trae email y nombre (ver docs/autenticacion.md).
 */
class CognitoTokenValidator implements OAuth2TokenValidator<Jwt> {

    private static final OAuth2Error INVALID = new OAuth2Error("invalid_token",
            "El token no es de este cliente de Cognito", null);

    private final String clientId;

    CognitoTokenValidator(String clientId) {
        this.clientId = clientId;
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt jwt) {
        String use = jwt.getClaimAsString("token_use");
        boolean ok = switch (use == null ? "" : use) {
            case "id" -> {
                List<String> aud = jwt.getAudience();
                yield aud != null && aud.contains(clientId);
            }
            case "access" -> clientId.equals(jwt.getClaimAsString("client_id"));
            default -> false;
        };
        return ok ? OAuth2TokenValidatorResult.success() : OAuth2TokenValidatorResult.failure(INVALID);
    }
}
