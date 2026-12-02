package logistica.juncan.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import logistica.juncan.legal.LegalService;
import logistica.juncan.organizations.CurrentUserService;
import logistica.juncan.shared.LegalAcceptanceRequiredException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Exige haber aceptado la versión vigente de las condiciones legales antes de usar la API: si
 * falta alguna, {@code 428} y la web o la app llevan a la pantalla de aceptación. Quedan fuera
 * {@code GET /api/me}, {@code /api/legal/**} (leer y aceptar) y el operador. Se desactiva con
 * {@code juncan.legal.require-acceptance=false} (lo hacen los tests salvo el del propio módulo).
 */
@Configuration
public class LegalAcceptanceInterceptor implements HandlerInterceptor, WebMvcConfigurer {

    private final LegalService legal;
    private final CurrentUserService currentUser;
    private final boolean required;

    public LegalAcceptanceInterceptor(LegalService legal, CurrentUserService currentUser,
            @Value("${juncan.legal.require-acceptance:true}") boolean required) {
        this.legal = legal;
        this.currentUser = currentUser;
        this.required = required;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        if (required) {
            registry.addInterceptor(this).addPathPatterns("/api/**").excludePathPatterns("/api/me", "/api/legal/**");
        }
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if ("OPTIONS".equals(request.getMethod()) || currentUser.isOperator()) {
            return true;
        }
        if (legal.hasPending(currentUser.currentUserId())) {
            throw new LegalAcceptanceRequiredException();
        }
        return true;
    }
}
