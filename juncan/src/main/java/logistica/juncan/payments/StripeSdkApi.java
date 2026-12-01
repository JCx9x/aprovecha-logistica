package logistica.juncan.payments;

import com.stripe.StripeClient;
import com.stripe.exception.StripeException;
import com.stripe.model.Account;
import com.stripe.model.PaymentIntent;
import com.stripe.model.checkout.Session;
import com.stripe.net.RequestOptions;
import com.stripe.param.AccountCreateParams;
import com.stripe.param.AccountLinkCreateParams;
import com.stripe.param.RefundCreateParams;
import com.stripe.param.TransferCreateParams;
import com.stripe.param.checkout.SessionCreateParams;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** {@link StripeApi} con el SDK oficial de Stripe para Java. */
@Component
class StripeSdkApi implements StripeApi {

    /** Una sesión de Checkout dura 30 minutos (el mínimo que admite Stripe). */
    private static final long CHECKOUT_TTL_SECONDS = 30 * 60;

    private final StripeSettings settings;
    private volatile StripeClient client;

    StripeSdkApi(StripeSettings settings) {
        this.settings = settings;
    }

    private StripeClient client() {
        if (!settings.enabled()) {
            throw new IllegalStateException("Stripe no está configurado (STRIPE_SECRET_KEY)");
        }
        if (client == null) {
            client = new StripeClient(settings.secretKey());
        }
        return client;
    }

    private static RequestOptions idempotent(String key) {
        return RequestOptions.builder().setIdempotencyKey(key).build();
    }

    @Override
    public String createExpressAccount(UUID orgId, String legalName, String countryCode) {
        AccountCreateParams params = AccountCreateParams.builder()
                .setType(AccountCreateParams.Type.EXPRESS)
                .setCountry(countryCode)
                .setBusinessType(AccountCreateParams.BusinessType.COMPANY)
                .setCompany(AccountCreateParams.Company.builder().setName(legalName).build())
                .setCapabilities(AccountCreateParams.Capabilities.builder()
                        .setCardPayments(AccountCreateParams.Capabilities.CardPayments.builder()
                                .setRequested(true).build())
                        .setTransfers(AccountCreateParams.Capabilities.Transfers.builder()
                                .setRequested(true).build())
                        .build())
                .putMetadata("org_id", orgId.toString())
                .build();
        return call("crear la cuenta de cobros", () ->
                client().v1().accounts().create(params, idempotent("account-" + orgId)).getId());
    }

    @Override
    public AccountState retrieveAccount(String accountId) {
        Account a = call("consultar la cuenta de cobros", () -> client().v1().accounts().retrieve(accountId));
        return accountState(a);
    }

    static AccountState accountState(Account a) {
        boolean transfers = a.getCapabilities() != null && "active".equals(a.getCapabilities().getTransfers());
        return new AccountState(Boolean.TRUE.equals(a.getDetailsSubmitted()), transfers,
                Boolean.TRUE.equals(a.getPayoutsEnabled()));
    }

    @Override
    public String createOnboardingLink(String accountId, String refreshUrl, String returnUrl) {
        AccountLinkCreateParams params = AccountLinkCreateParams.builder()
                .setAccount(accountId)
                .setRefreshUrl(refreshUrl)
                .setReturnUrl(returnUrl)
                .setType(AccountLinkCreateParams.Type.ACCOUNT_ONBOARDING)
                .build();
        return call("abrir el alta en Stripe", () -> client().v1().accountLinks().create(params).getUrl());
    }

    @Override
    public String createDashboardLink(String accountId) {
        return call("abrir el panel de Stripe",
                () -> client().v1().accounts().loginLinks().create(accountId).getUrl());
    }

    @Override
    public CheckoutSession createCheckoutSession(CheckoutRequest r) {
        SessionCreateParams params = SessionCreateParams.builder()
                .setMode(SessionCreateParams.Mode.PAYMENT)
                .setSuccessUrl(r.successUrl())
                .setCancelUrl(r.cancelUrl())
                .setClientReferenceId(r.bookingId().toString())
                .setExpiresAt(Instant.now().getEpochSecond() + CHECKOUT_TTL_SECONDS)
                .putMetadata("booking_id", r.bookingId().toString())
                .putMetadata("payment_id", r.paymentId().toString())
                .addLineItem(SessionCreateParams.LineItem.builder()
                        .setQuantity(1L)
                        .setPriceData(SessionCreateParams.LineItem.PriceData.builder()
                                .setCurrency(r.currency())
                                .setUnitAmount((long) r.amountCents())
                                .setProductData(SessionCreateParams.LineItem.PriceData.ProductData.builder()
                                        .setName(r.description())
                                        .build())
                                .build())
                        .build())
                // separate charges and transfers: el grupo une el cobro con la transferencia posterior
                .setPaymentIntentData(SessionCreateParams.PaymentIntentData.builder()
                        .setTransferGroup(r.bookingId().toString())
                        .putMetadata("booking_id", r.bookingId().toString())
                        .putMetadata("payment_id", r.paymentId().toString())
                        .build())
                .build();
        Session s = call("preparar el pago", () -> client().v1().checkout().sessions().create(params));
        return new CheckoutSession(s.getId(), s.getUrl(),
                OffsetDateTime.ofInstant(Instant.ofEpochSecond(s.getExpiresAt()), ZoneOffset.UTC));
    }

    @Override
    public CheckoutSessionState retrieveCheckoutSession(String sessionId) {
        Session s = call("consultar el pago", () -> client().v1().checkout().sessions().retrieve(sessionId));
        return new CheckoutSessionState(s.getStatus(), s.getPaymentStatus(), s.getPaymentIntent());
    }

    @Override
    public String createTransfer(TransferRequest r) {
        return call("transferir al transportista", () -> {
            PaymentIntent pi = client().v1().paymentIntents().retrieve(r.paymentIntentId());
            TransferCreateParams params = TransferCreateParams.builder()
                    .setAmount((long) r.amountCents())
                    .setCurrency(r.currency())
                    .setDestination(r.destinationAccount())
                    .setTransferGroup(r.bookingId().toString())
                    .setSourceTransaction(pi.getLatestCharge())
                    .putMetadata("booking_id", r.bookingId().toString())
                    .putMetadata("payment_id", r.paymentId().toString())
                    .build();
            return client().v1().transfers().create(params, idempotent("transfer-" + r.paymentId())).getId();
        });
    }

    @Override
    public String createRefund(RefundRequest r) {
        return call("reembolsar al cargador", () -> {
            RefundCreateParams params = RefundCreateParams.builder()
                    .setPaymentIntent(r.paymentIntentId())
                    .setAmount((long) r.amountCents())
                    .putMetadata("booking_id", r.bookingId().toString())
                    .putMetadata("payment_id", r.paymentId().toString())
                    .build();
            return client().v1().refunds().create(params, idempotent("refund-" + r.paymentId())).getId();
        });
    }

    @Override
    public void expireCheckoutSession(String sessionId) {
        call("cerrar la página de pago", () -> client().v1().checkout().sessions().expire(sessionId));
    }

    @FunctionalInterface
    private interface StripeCall<T> {
        T run() throws StripeException;
    }

    private static <T> T call(String action, StripeCall<T> call) {
        try {
            return call.run();
        } catch (StripeException e) {
            throw new PaymentProviderException("No se ha podido %s: %s".formatted(action, e.getMessage()), e);
        }
    }
}
