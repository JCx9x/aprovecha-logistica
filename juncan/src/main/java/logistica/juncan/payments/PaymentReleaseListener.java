package logistica.juncan.payments;

import logistica.juncan.bookings.BookingStatus;
import logistica.juncan.bookings.BookingStatusChanged;
import logistica.juncan.bookings.IncidentResolved;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Mueve el dinero cuando cambia la operación, siempre después del commit (si Stripe falla, el
 * cambio no se deshace: el motivo queda en el pago y el operador lo reintenta):
 * <ul>
 *   <li>Reserva entregada (E11-3): programa la transferencia al transportista pasado el retraso
 *       configurado ({@link PaymentReleaseScheduler}), salvo incidencia abierta.</li>
 *   <li>Reserva cancelada (E9-4): reembolsa al cargador según la política de cancelación.</li>
 *   <li>Incidencia resuelta (E11-4): reembolsa o libera según la decisión del operador.</li>
 * </ul>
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
            payments.scheduleRelease(event.bookingId());
        } else if (event.to() == BookingStatus.CANCELLED) {
            payments.refund(event.bookingId());
        }
    }

    /** Dentro de la transacción de la resolución: si el reembolso es imposible, se deshace. */
    @EventListener
    void checkIncidentResolution(IncidentResolved event) {
        payments.checkIncidentResolution(event);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void onIncidentResolved(IncidentResolved event) {
        payments.applyIncidentResolution(event);
    }
}
