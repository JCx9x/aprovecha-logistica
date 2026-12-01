package logistica.juncan.payments;

import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Configuración de Stripe ({@code juncan.payments.*}, ver docs/pagos.md). Sin clave secreta los
 * pagos quedan desactivados y la plataforma funciona como antes: las reservas se crean sin cobro
 * y no se pide cuenta de Stripe al transportista.
 *
 * <p>Mientras no esté validada la figura legal, solo se admiten claves de prueba
 * ({@code sk_test_…}): una clave {@code live} hace fallar el arranque salvo que se active
 * {@code juncan.payments.stripe.allow-live} a propósito.
 */
@Component
public class StripeSettings {

    private final String secretKey;
    private final List<String> webhookSecrets;
    private final String webBaseUrl;
    private final String currency;

    public StripeSettings(@Value("${juncan.payments.stripe.secret-key:}") String secretKey,
            @Value("${juncan.payments.stripe.webhook-secret:}") String webhookSecret,
            @Value("${juncan.payments.stripe.allow-live:false}") boolean allowLive,
            @Value("${juncan.payments.web-base-url:http://localhost:5173}") String webBaseUrl,
            @Value("${juncan.payments.currency:eur}") String currency) {
        this.secretKey = secretKey.trim();
        if (isLiveKey(this.secretKey) && !allowLive) {
            throw new IllegalStateException("STRIPE_SECRET_KEY es una clave live: los pagos solo están "
                    + "habilitados en modo de pruebas (sk_test_…). Ver docs/pagos.md");
        }
        // Varios secretos separados por comas: el endpoint de la cuenta y el de Connect tienen uno cada uno
        this.webhookSecrets = Arrays.stream(webhookSecret.split(",")).map(String::trim).filter(s -> !s.isEmpty())
                .toList();
        this.webBaseUrl = webBaseUrl.replaceAll("/+$", "");
        this.currency = currency;
    }

    private static boolean isLiveKey(String key) {
        return key.startsWith("sk_live_") || key.startsWith("rk_live_");
    }

    /** Hay clave secreta: los pagos están activos. */
    public boolean enabled() {
        return !secretKey.isEmpty();
    }

    String secretKey() {
        return secretKey;
    }

    List<String> webhookSecrets() {
        return webhookSecrets;
    }

    /** URL de la web, para volver de Stripe (onboarding y Checkout). */
    String webUrl(String path) {
        return webBaseUrl + path;
    }

    String currency() {
        return currency;
    }
}
