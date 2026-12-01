package logistica.juncan.payments;

import logistica.juncan.bookings.BookingStatus;
import logistica.juncan.bookings.BookingStatusChanged;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Cuando una reserva queda entregada (prueba de entrega, E11-3) y esa transacción se confirma,
 * transfiere al transportista su parte del pago retenido. Si Stripe falla, la entrega no se
 * deshace: el pago sigue {@code held} con el motivo y el operador puede reintentarlo.
 */
@Component
class PaymentReleaseListener {

    private final PaymentService payments;

    PaymentReleaseListener(PaymentService payments) {
        this.payments = payments;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void onStatusChanged(BookingStatusChanged event) {
        if (event.to() == BookingStatus.DELIVERED) {
            payments.release(event.bookingId());
        }
    }
}
