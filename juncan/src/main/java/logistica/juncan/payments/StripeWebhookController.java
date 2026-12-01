package logistica.juncan.payments;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * Webhook de Stripe (eventos de la cuenta de la plataforma y de las cuentas conectadas). Es
 * público (sin JWT): la autenticidad la da la firma {@code Stripe-Signature}.
 */
@RestController
public class StripeWebhookController {

    private final StripeWebhookParser parser;
    private final StripeWebhookService service;

    public StripeWebhookController(StripeWebhookParser parser, StripeWebhookService service) {
        this.parser = parser;
        this.service = service;
    }

    @PostMapping("/api/public/stripe/webhook")
    public ResponseEntity<Void> receive(@RequestBody String payload,
            @RequestHeader(name = "Stripe-Signature", required = false) String signature) {
        service.handle(parser.parse(payload, signature));
        return ResponseEntity.ok().build();
    }
}
