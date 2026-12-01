package logistica.juncan.payments;

import java.util.UUID;
import logistica.juncan.organizations.OrganizationService;
import logistica.juncan.payments.PaymentDtos.PaymentResponse;
import logistica.juncan.shared.ForbiddenException;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Acciones del operador sobre pagos: reintentar la transferencia al transportista o el reembolso
 * al cargador si Stripe falló.
 */
@RestController
public class OperatorPaymentController {

    private final PaymentService payments;
    private final OrganizationService organizations;

    public OperatorPaymentController(PaymentService payments, OrganizationService organizations) {
        this.payments = payments;
        this.organizations = organizations;
    }

    @PostMapping("/api/operator/bookings/{bookingId}/payment/release")
    public PaymentResponse release(@PathVariable UUID bookingId) {
        if (!organizations.isOperator()) {
            throw new ForbiddenException("Solo el operador puede reintentar una transferencia");
        }
        return payments.retryRelease(bookingId);
    }

    @PostMapping("/api/operator/bookings/{bookingId}/payment/refund")
    public PaymentResponse refund(@PathVariable UUID bookingId) {
        if (!organizations.isOperator()) {
            throw new ForbiddenException("Solo el operador puede reintentar un reembolso");
        }
        return payments.retryRefund(bookingId);
    }
}
