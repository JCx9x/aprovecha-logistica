package logistica.juncan.payments;

import logistica.juncan.payments.StripeWebhookParser.WebhookEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Procesa los webhooks de Stripe una sola vez por evento: registra el id en
 * {@code stripe_webhook_events} en la misma transacción que aplica el cambio, así un reenvío no
 * hace nada y un fallo deshace el registro para que Stripe lo reintente.
 */
@Service
class StripeWebhookService {

    private static final Logger log = LoggerFactory.getLogger(StripeWebhookService.class);

    private final StripeWebhookEventRepository processed;
    private final PaymentService payments;
    private final PayoutAccountService payoutAccounts;

    StripeWebhookService(StripeWebhookEventRepository processed, PaymentService payments,
            PayoutAccountService payoutAccounts) {
        this.processed = processed;
        this.payments = payments;
        this.payoutAccounts = payoutAccounts;
    }

    @Transactional
    void handle(WebhookEvent event) {
        if (processed.register(event.id(), event.type()) == 0) {
            log.debug("Webhook de Stripe {} ya procesado", event.id());
            return;
        }
        switch (event.type()) {
            case "checkout.session.completed", "checkout.session.async_payment_succeeded" ->
                    payments.onCheckoutSession(event.string("id"), event.string("status"),
                            event.string("payment_status"), event.string("payment_intent"));
            case "checkout.session.async_payment_failed" -> payments.onCheckoutFailed(event.string("id"));
            case "checkout.session.expired" -> payments.onCheckoutExpired(event.string("id"));
            case "charge.refunded" -> {
                if (event.bool("refunded")) {
                    payments.onRefunded(event.string("payment_intent"));
                }
            }
            case "account.updated" -> payoutAccounts.applyAccountUpdate(event.string("id"), event.accountState());
            default -> log.debug("Webhook de Stripe {} ignorado", event.type());
        }
    }
}
