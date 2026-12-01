package logistica.juncan.payments;

import java.util.UUID;
import logistica.juncan.payments.PaymentDtos.PaymentResponse;
import logistica.juncan.payments.PaymentDtos.PayoutAccountResponse;
import logistica.juncan.payments.PaymentDtos.RedirectResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Cuenta de cobros del transportista (E9-1) y pago de una reserva (E9-2). */
@RestController
@RequestMapping("/api/organizations/{orgId}")
public class PaymentController {

    private final PayoutAccountService payoutAccounts;
    private final PaymentService payments;

    public PaymentController(PayoutAccountService payoutAccounts, PaymentService payments) {
        this.payoutAccounts = payoutAccounts;
        this.payments = payments;
    }

    @GetMapping("/payout-account")
    public PayoutAccountResponse payoutAccount(@PathVariable UUID orgId) {
        return payoutAccounts.status(orgId);
    }

    @PostMapping("/payout-account/onboarding-link")
    public RedirectResponse onboardingLink(@PathVariable UUID orgId) {
        return new RedirectResponse(payoutAccounts.onboardingLink(orgId));
    }

    @PostMapping("/payout-account/dashboard-link")
    public RedirectResponse dashboardLink(@PathVariable UUID orgId) {
        return new RedirectResponse(payoutAccounts.dashboardLink(orgId));
    }

    @GetMapping("/bookings/{bookingId}/payment")
    public PaymentResponse payment(@PathVariable UUID orgId, @PathVariable UUID bookingId) {
        return payments.get(orgId, bookingId);
    }

    @PostMapping("/bookings/{bookingId}/payment/checkout")
    public RedirectResponse checkout(@PathVariable UUID orgId, @PathVariable UUID bookingId) {
        return new RedirectResponse(payments.checkout(orgId, bookingId));
    }
}
