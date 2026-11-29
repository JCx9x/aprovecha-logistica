package logistica.juncan.organizations;

import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Usuario que hace la petición. Con seguridad activa sale del JWT de Cognito ({@code sub},
 * {@code email}, {@code name}) y se da de alta en {@code users} la primera vez. Con el perfil
 * {@code local} (sin token) se usa un usuario de desarrollo fijo.
 *
 * <p>Provisional hasta E2-1: todavía no se comprueban las membresías.
 */
@Service
public class CurrentUserService {

    static final String LOCAL_SUB = "local-dev";

    private final UserRepository users;

    public CurrentUserService(UserRepository users) {
        this.users = users;
    }

    @Transactional
    public UUID currentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth instanceof JwtAuthenticationToken token) {
            String sub = token.getToken().getSubject();
            String email = token.getToken().getClaimAsString("email");
            String name = token.getToken().getClaimAsString("name");
            String finalEmail = email != null ? email : sub + "@sin-email.invalid";
            return resolve(sub, finalEmail, name != null ? name : finalEmail);
        }
        return resolve(LOCAL_SUB, "dev@localhost", "Usuario de desarrollo");
    }

    private UUID resolve(String sub, String email, String name) {
        return users.findByCognitoSub(sub).map(User::getId).orElseGet(() -> provision(sub, email, name));
    }

    private UUID provision(String sub, String email, String name) {
        users.insertIfAbsent(sub, email, name);
        return users.findByCognitoSub(sub).orElseThrow().getId();
    }
}
