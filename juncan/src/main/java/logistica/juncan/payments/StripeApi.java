package logistica.juncan.payments;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Llamadas a la API de Stripe que usa la plataforma. La implementación real es
 * {@link StripeSdkApi}; los tests la sustituyen por un mock. Los errores de Stripe llegan como
 * {@link PaymentProviderException}.
 */
public interface StripeApi {

    /** Estado de una cuenta conectada que nos interesa. */
    record AccountState(boolean detailsSubmitted, boolean transfersActive, boolean payoutsEnabled) {
    }

    record CheckoutSession(String id, String url, OffsetDateTime expiresAt) {
    }

    /** Estado de una sesión de Checkout ({@code paymentStatus}: {@code paid}, {@code unpaid}…). */
    record CheckoutSessionState(String status, String paymentStatus, String paymentIntentId) {
    }

    record CheckoutRequest(UUID bookingId, UUID paymentId, int amountCents, String currency, String description,
            String successUrl, String cancelUrl) {
    }

    record TransferRequest(UUID bookingId, UUID paymentId, String paymentIntentId, String destinationAccount,
            int amountCents, String currency) {
    }

    /** Crea la cuenta Express de la empresa transportista y devuelve su id ({@code acct_…}). */
    String createExpressAccount(UUID orgId, String legalName, String countryCode);

    AccountState retrieveAccount(String accountId);

    /** Enlace de un solo uso al onboarding alojado por Stripe. */
    String createOnboardingLink(String accountId, String refreshUrl, String returnUrl);

    /** Enlace de un solo uso al panel Express del transportista (cobros y transferencias). */
    String createDashboardLink(String accountId);

    CheckoutSession createCheckoutSession(CheckoutRequest request);

    CheckoutSessionState retrieveCheckoutSession(String sessionId);

    /**
     * Transfiere a la cuenta conectada parte de un cobro ya hecho (vinculada al cargo con
     * {@code source_transaction}, así no depende del saldo disponible) y devuelve su id. Es
     * idempotente por pago: repetirla no transfiere dos veces.
     */
    String createTransfer(TransferRequest request);
}
