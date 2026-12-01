package logistica.juncan.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtDecoders;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.SupplierJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Seguridad de la API.
 *
 * <p>Con {@code app.security.enabled=true} (por defecto) la API exige un JWT de Amazon Cognito (o,
 * en desarrollo, de Keycloak); el emisor se configura con {@code OIDC_ISSUER_URI} y el cliente de
 * aplicación con {@code OIDC_CLIENT_ID}. Los permisos por empresa los aplica
 * {@link OrganizationAccessInterceptor}. Configuración paso a paso en docs/autenticacion.md. En local se puede
 * desactivar con el perfil {@code local} mientras no exista el user pool.
 */
@Configuration
public class SecurityConfig {

    /**
     * {@code /ws} es el handshake del chat (STOMP): el navegador no puede mandar cabeceras ahí y
     * el JWT se comprueba en el frame {@code CONNECT} ({@code chat.ChatWebSocketConfig}).
     */
    private static final String[] PUBLIC_PATHS = {"/actuator/health/**", "/actuator/info", "/api/public/**", "/ws"};

    @Bean
    @ConditionalOnProperty(name = "app.security.enabled", havingValue = "true", matchIfMissing = true)
    SecurityFilterChain jwtSecurity(HttpSecurity http) throws Exception {
        return baseConfig(http)
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(PUBLIC_PATHS).permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(oauth -> oauth.jwt(Customizer.withDefaults()))
                .build();
    }

    @Bean
    @ConditionalOnProperty(name = "app.security.enabled", havingValue = "false")
    SecurityFilterChain openSecurity(HttpSecurity http) throws Exception {
        return baseConfig(http)
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
                .build();
    }

    /**
     * Decodificador de JWT del proveedor OIDC (Cognito o, en desarrollo, Keycloak): emisor
     * ({@code OIDC_ISSUER_URI}) y, si se define {@code OIDC_CLIENT_ID}, cliente de aplicación. Las
     * claves se descargan en la primera petición, no al arrancar, del emisor o de
     * {@code OIDC_JWK_SET_URI} si el backend no llega al emisor por la misma URL que el navegador
     * (Keycloak en docker compose).
     */
    @Bean
    @ConditionalOnProperty(name = "app.security.enabled", havingValue = "true", matchIfMissing = true)
    JwtDecoder jwtDecoder(@Value("${spring.security.oauth2.resourceserver.jwt.issuer-uri}") String issuer,
            @Value("${app.security.client-id:}") String clientId,
            @Value("${app.security.jwk-set-uri:}") String jwkSetUri) {
        return new SupplierJwtDecoder(() -> {
            NimbusJwtDecoder decoder = jwkSetUri.isBlank()
                    ? JwtDecoders.fromIssuerLocation(issuer)
                    : NimbusJwtDecoder.withJwkSetUri(jwkSetUri).build();
            OAuth2TokenValidator<Jwt> validator = clientId.isBlank()
                    ? JwtValidators.createDefaultWithIssuer(issuer)
                    : new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefaultWithIssuer(issuer),
                            new ClientTokenValidator(clientId));
            decoder.setJwtValidator(validator);
            return decoder;
        });
    }

    private HttpSecurity baseConfig(HttpSecurity http) throws Exception {
        return http
                .csrf(csrf -> csrf.disable())
                .cors(Customizer.withDefaults())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS));
    }
}
