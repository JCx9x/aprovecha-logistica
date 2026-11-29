package logistica.juncan.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import logistica.juncan.organizations.OrganizationAccess;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Comprueba la pertenencia a la empresa en todas las rutas {@code /api/organizations/{orgId}/…}
 * antes de llegar al controlador (ver {@link OrganizationAccess}).
 */
@Configuration
public class OrganizationAccessInterceptor implements HandlerInterceptor, WebMvcConfigurer {

    private static final Pattern ORG_PATH = Pattern.compile("^/api/organizations/([0-9a-fA-F-]{36})(/.*)?$");

    private final OrganizationAccess access;

    public OrganizationAccessInterceptor(OrganizationAccess access) {
        this.access = access;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this).addPathPatterns("/api/organizations/**");
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        Matcher m = ORG_PATH.matcher(request.getRequestURI().substring(request.getContextPath().length()));
        if (m.matches()) {
            UUID orgId;
            try {
                orgId = UUID.fromString(m.group(1));
            } catch (IllegalArgumentException e) {
                return true; // el controlador responde 400
            }
            access.check(orgId);
        }
        return true;
    }
}
