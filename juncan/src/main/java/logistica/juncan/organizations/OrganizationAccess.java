package logistica.juncan.organizations;

import java.util.UUID;
import logistica.juncan.shared.ForbiddenException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Permisos por empresa (E2-1, regla 4 de AGENTS.md): con la seguridad activa, solo los miembros
 * de una empresa (o un operador) acceden a sus rutas {@code /api/organizations/{orgId}/…}. Con el
 * perfil {@code local} ({@code app.security.enabled=false}) no se comprueba nada.
 *
 * <p>Lo aplica {@code config.OrganizationAccessInterceptor} a todas las rutas de empresa. Dentro de
 * la empresa, la contraparte sigue viendo solo lo compartido por coincidencias y reservas, y eso
 * lo resuelve cada servicio.
 */
@Service
@Transactional(readOnly = true)
public class OrganizationAccess {

    private final boolean enforced;
    private final MembershipRepository memberships;
    private final OrganizationRepository organizations;
    private final CurrentUserService currentUser;

    public OrganizationAccess(@Value("${app.security.enabled:true}") boolean enforced,
            MembershipRepository memberships, OrganizationRepository organizations,
            CurrentUserService currentUser) {
        this.enforced = enforced;
        this.memberships = memberships;
        this.organizations = organizations;
        this.currentUser = currentUser;
    }

    /** Se comprueban permisos y el usuario no es operador. */
    public boolean restricted() {
        return enforced && !currentUser.isOperator();
    }

    /**
     * Lanza {@link ForbiddenException} (403) si el usuario no es miembro de una empresa que existe.
     * Si la empresa no existe se deja pasar para que el controlador responda 404.
     */
    @Transactional
    public void check(UUID orgId) {
        if (!restricted() || !organizations.existsById(orgId)) {
            return;
        }
        if (!memberships.existsByUserIdAndOrgId(currentUser.currentUserId(), orgId)) {
            throw new ForbiddenException("No perteneces a esta empresa");
        }
    }
}
