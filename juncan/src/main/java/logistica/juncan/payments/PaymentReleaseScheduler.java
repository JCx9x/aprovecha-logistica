package logistica.juncan.payments;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Lanza las transferencias al transportista cuyo retraso tras la entrega ya ha pasado. Cada una
 * va en su propia transacción ({@link PaymentService#release}), así que un fallo no frena las demás.
 * Con varias instancias, el bloqueo del pago evita transferir dos veces (y Stripe recibe la misma
 * clave de idempotencia).
 */
@Component
public class PaymentReleaseScheduler {

    private static final Logger log = LoggerFactory.getLogger(PaymentReleaseScheduler.class);

    private final PaymentService payments;

    PaymentReleaseScheduler(PaymentService payments) {
        this.payments = payments;
    }

    @Scheduled(fixedDelayString = "${juncan.payments.release-check-interval:PT5M}",
            initialDelayString = "${juncan.payments.release-check-interval:PT5M}")
    void run() {
        releaseDue(OffsetDateTime.now(ZoneOffset.UTC));
    }

    /** Transfiere lo que toca a fecha de {@code now}; devuelve cuántas transferencias intentó. */
    public int releaseDue(OffsetDateTime now) {
        int count = 0;
        for (UUID bookingId : payments.dueForRelease(now)) {
            try {
                payments.release(bookingId);
                count++;
            } catch (RuntimeException e) {
                log.error("Reserva {}: falló la transferencia programada", bookingId, e);
            }
        }
        return count;
    }
}
