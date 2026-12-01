package logistica.juncan.payments;

import com.stripe.exception.SignatureVerificationException;
import com.stripe.net.Webhook;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Verifica la firma de un webhook de Stripe ({@code Stripe-Signature}) con el secreto del
 * endpoint y extrae lo que usa la plataforma. El JSON se lee directamente (no con los modelos
 * del SDK) para no depender de que la versión de la API de la cuenta coincida con la del SDK.
 */
@Component
class StripeWebhookParser {

    /** Evento verificado: id, tipo, cuenta conectada (eventos de Connect) y {@code data.object}. */
    record WebhookEvent(String id, String type, String account, JsonNode object) {

        /** Campo de texto; si viene expandido como objeto, su {@code id}. */
        String string(String field) {
            JsonNode e = object.path(field);
            return e.isObject() ? text(e.path("id")) : text(e);
        }

        boolean bool(String field) {
            return object.path(field).asBoolean(false);
        }

        String metadata(String key) {
            return text(object.path("metadata").path(key));
        }

        /** Estado de la cuenta en un evento {@code account.updated}. */
        StripeApi.AccountState accountState() {
            boolean transfers = "active".equals(text(object.path("capabilities").path("transfers")));
            return new StripeApi.AccountState(bool("details_submitted"), transfers, bool("payouts_enabled"));
        }

        private static String text(JsonNode e) {
            return e.isMissingNode() || e.isNull() ? null : e.asString();
        }
    }

    private final StripeSettings settings;
    private final ObjectMapper json;

    StripeWebhookParser(StripeSettings settings, ObjectMapper json) {
        this.settings = settings;
        this.json = json;
    }

    WebhookEvent parse(String payload, String signature) {
        if (settings.webhookSecrets().isEmpty()) {
            // Sin secreto no se puede verificar nada: el endpoint no existe
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Los webhooks de Stripe no están configurados");
        }
        if (signature == null || !verified(payload, signature)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Firma de Stripe no válida");
        }
        JsonNode event = json.readTree(payload);
        JsonNode account = event.path("account");
        return new WebhookEvent(event.path("id").asString(), event.path("type").asString(),
                account.isMissingNode() || account.isNull() ? null : account.asString(),
                event.path("data").path("object"));
    }

    private boolean verified(String payload, String signature) {
        for (String secret : settings.webhookSecrets()) {
            try {
                Webhook.Signature.verifyHeader(payload, signature, secret, Webhook.DEFAULT_TOLERANCE);
                return true;
            } catch (SignatureVerificationException e) {
                // probar con el siguiente secreto
            }
        }
        return false;
    }
}
