package logistica.juncan.payments;

import java.util.Optional;
import java.util.UUID;
import logistica.juncan.organizations.OrgKind;
import logistica.juncan.organizations.Organization;
import logistica.juncan.organizations.OrganizationService;
import logistica.juncan.payments.PaymentDtos.PayoutAccountResponse;
import logistica.juncan.shared.BusinessRuleException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cuenta de cobros del transportista (E9-1): Stripe Connect con cuentas Express. Stripe aloja el
 * alta y verifica la identidad (KYC) y la cuenta bancaria; la plataforma solo guarda el id de la
 * cuenta y si ya puede recibir transferencias.
 *
 * <p>Con los pagos activos, no se acepta una oferta si el transportista no tiene la cuenta activa
 * ({@link #requireReadyToBeBooked}). Sin claves de Stripe no se exige nada.
 */
@Service
@Transactional(readOnly = true)
public class PayoutAccountService {

    private final StripeSettings settings;
    private final StripeApi stripe;
    private final StripeAccountRepository accounts;
    private final OrganizationService organizations;

    public PayoutAccountService(StripeSettings settings, StripeApi stripe, StripeAccountRepository accounts,
            OrganizationService organizations) {
        this.settings = settings;
        this.stripe = stripe;
        this.accounts = accounts;
        this.organizations = organizations;
    }

    /** Estado de la cuenta; si el alta está a medias, se consulta a Stripe por si ya ha terminado. */
    @Transactional
    public PayoutAccountResponse status(UUID orgId) {
        organizations.get(orgId);
        if (!settings.enabled()) {
            return new PayoutAccountResponse(false, "disabled", false, false, false);
        }
        return accounts.findById(orgId).map(this::refreshIfPending).map(PayoutAccountService::toResponse)
                .orElse(new PayoutAccountResponse(true, "not_connected", false, false, false));
    }

    /**
     * Enlace al alta de Stripe. La primera vez crea la cuenta Express de la empresa. Al terminar
     * (o si el enlace caduca), Stripe vuelve a «Empresas y vehículos» de la web.
     */
    @Transactional
    public String onboardingLink(UUID orgId) {
        requireEnabled();
        Organization org = organizations.get(orgId);
        if (org.getKind() == OrgKind.SHIPPER) {
            throw new BusinessRuleException("Solo las empresas transportistas cobran a través de la plataforma");
        }
        StripeAccount account = accounts.findById(orgId).orElseGet(() -> accounts.save(new StripeAccount(orgId,
                stripe.createExpressAccount(orgId, org.getLegalName(), org.getCountryCode()))));
        return stripe.createOnboardingLink(account.getStripeAccountId(),
                settings.webUrl("/empresas?stripe=refresh"), settings.webUrl("/empresas?stripe=return"));
    }

    /** Enlace al panel Express, donde el transportista ve sus cobros y transferencias. */
    public String dashboardLink(UUID orgId) {
        requireEnabled();
        organizations.get(orgId);
        StripeAccount account = accounts.findById(orgId).filter(StripeAccount::isDetailsSubmitted)
                .orElseThrow(() -> new BusinessRuleException("Primero completa el alta de cobros en Stripe"));
        return stripe.createDashboardLink(account.getStripeAccountId());
    }

    /**
     * E9-1: con los pagos activos, el transportista tiene que poder cobrar antes de aceptar una
     * oferta con él (sea quien sea quien acepta).
     */
    @Transactional
    public void requireReadyToBeBooked(UUID carrierOrgId) {
        if (!settings.enabled()) {
            return;
        }
        boolean ready = accounts.findById(carrierOrgId).map(this::refreshIfPending).map(StripeAccount::isReady)
                .orElse(false);
        if (!ready) {
            throw new BusinessRuleException("El transportista todavía no ha activado los cobros con Stripe: "
                    + "no se puede aceptar la oferta hasta que lo haga");
        }
    }

    /** Cuenta de destino de las transferencias, si el transportista puede recibirlas. */
    Optional<String> destinationFor(UUID carrierOrgId) {
        return accounts.findById(carrierOrgId).filter(StripeAccount::isReady).map(StripeAccount::getStripeAccountId);
    }

    /** Webhook {@code account.updated}. Las cuentas que no son nuestras se ignoran. */
    @Transactional
    void applyAccountUpdate(String stripeAccountId, StripeApi.AccountState state) {
        accounts.findByStripeAccountId(stripeAccountId).ifPresent(a -> a.update(state));
    }

    private StripeAccount refreshIfPending(StripeAccount account) {
        if (!account.isReady()) {
            account.update(stripe.retrieveAccount(account.getStripeAccountId()));
        }
        return account;
    }

    private void requireEnabled() {
        if (!settings.enabled()) {
            throw new BusinessRuleException("Los pagos no están configurados en este entorno");
        }
    }

    private static PayoutAccountResponse toResponse(StripeAccount a) {
        return new PayoutAccountResponse(true, a.isReady() ? "active" : "pending", a.isDetailsSubmitted(),
                a.isTransfersActive(), a.isPayoutsEnabled());
    }
}
