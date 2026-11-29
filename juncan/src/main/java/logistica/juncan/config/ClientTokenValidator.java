package logistica.juncan.config;

import java.util.List;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Comprueba que el JWT es de nuestro cliente de aplicación ({@code OIDC_CLIENT_ID}).
 *
 * <ul>
 *   <li>Cognito marca el tipo en {@code token_use}: el de ID lleva el cliente en {@code aud} y el
 *       de acceso en {@code client_id}.</li>
 *   <li>Keycloak (desarrollo) y otros proveedores OIDC: cliente en {@code azp} o en {@code aud}.</li>
 * </ul>
 * La web envía el token de ID porque es el que trae email y nombre (ver docs/autenticacion.md).
 */
class ClientTokenValidator implements OAuth2TokenValidator<Jwt> {

    private static final OAuth2Error INVALID = new OAuth2Error("invalid_token",
            "El token no es de este cliente de aplicación", null);

    private final String clientId;

    ClientTokenValidator(String clientId) {
        this.clientId = clientId;
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt jwt) {
        String use = jwt.getClaimAsString("token_use");
        boolean ok;
        if (use == null) {
            ok = clientId.equals(jwt.getClaimAsString("azp")) || audienceContains(jwt);
        } else {
            ok = switch (use) {
                case "id" -> audienceContains(jwt);
                case "access" -> clientId.equals(jwt.getClaimAsString("client_id"));
                default -> false;
            };
        }
        return ok ? OAuth2TokenValidatorResult.success() : OAuth2TokenValidatorResult.failure(INVALID);
    }

    private boolean audienceContains(Jwt jwt) {
        List<String> aud = jwt.getAudience();
        return aud != null && aud.contains(clientId);
    }
}
