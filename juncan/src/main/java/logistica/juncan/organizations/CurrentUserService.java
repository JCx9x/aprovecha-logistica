package logistica.juncan.organizations;

import java.util.List;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Usuario que hace la petición. Con seguridad activa sale del JWT de Cognito ({@code sub},
 * {@code email}, {@code name}) y se da de alta en {@code users} la primera vez; si un token
 * posterior trae otro email o nombre, se actualizan. Con el perfil {@code local} (sin token) se usa
 * un usuario de desarrollo fijo.
 *
 * <p>El token de acceso de Cognito no lleva email ni nombre: la web envía el token de ID (ver
 * docs/autenticacion.md). Si llega sin email, se guarda uno provisional que se corrige después.
 */
@Service
public class CurrentUserService {

    static final String LOCAL_SUB = "local-dev";
    static final String PLACEHOLDER_EMAIL_DOMAIN = "@sin-email.invalid";
    /** Grupo del operador de la plataforma (backoffice): ve todas las empresas. */
    public static final String OPERATOR_GROUP = "operators";

    private final UserRepository users;

    public CurrentUserService(UserRepository users) {
        this.users = users;
    }

    @Transactional
    public UUID currentUserId() {
        Jwt jwt = currentJwt();
        if (jwt == null) {
            return resolve(LOCAL_SUB, null, null);
        }
        return resolve(jwt.getSubject(), jwt.getClaimAsString("email"), jwt.getClaimAsString("name"));
    }

    /** Pertenece al grupo {@value #OPERATOR_GROUP} ({@code cognito:groups} en Cognito, {@code groups} en Keycloak). */
    public boolean isOperator() {
        Jwt jwt = currentJwt();
        if (jwt == null) {
            return false;
        }
        return hasGroup(jwt, "cognito:groups") || hasGroup(jwt, "groups");
    }

    private static boolean hasGroup(Jwt jwt, String claim) {
        List<String> groups = jwt.getClaimAsStringList(claim);
        return groups != null && groups.contains(OPERATOR_GROUP);
    }

    private static Jwt currentJwt() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth instanceof JwtAuthenticationToken token ? token.getToken() : null;
    }

    private UUID resolve(String sub, String email, String name) {
        return users.findByCognitoSub(sub)
                .map(user -> {
                    user.updateProfile(email, name);
                    return user.getId();
                })
                .orElseGet(() -> provision(sub, email, name));
    }

    private UUID provision(String sub, String email, String name) {
        String finalEmail;
        String finalName;
        if (LOCAL_SUB.equals(sub)) {
            finalEmail = "dev@localhost";
            finalName = "Usuario de desarrollo";
        } else {
            finalEmail = email != null ? email : sub + PLACEHOLDER_EMAIL_DOMAIN;
            finalName = name != null ? name : finalEmail;
        }
        users.insertIfAbsent(sub, finalEmail, finalName);
        return users.findByCognitoSub(sub).orElseThrow().getId();
    }
}
