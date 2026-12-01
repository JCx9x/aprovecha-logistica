package logistica.juncan.bookings;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.OffsetDateTime;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Política de cancelación de una reserva (E9-4), siempre antes de la recogida:
 * <ul>
 *   <li>Si cancela el <b>transportista</b>, el cargador recupera todo lo pagado.</li>
 *   <li>Si cancela el <b>cargador</b> con al menos {@code juncan.bookings.cancellation.free-hours}
 *       horas de antelación sobre el inicio de la ventana de recogida, también recupera todo.</li>
 *   <li>Si el cargador cancela más tarde, se queda sin {@code late-fee-percent} % del precio, que
 *       se transfiere al transportista como compensación (la plataforma no cobra comisión).</li>
 * </ul>
 */
@Component
public class CancellationPolicy {

    private final int freeHours;
    private final BigDecimal lateFeePercent;

    public CancellationPolicy(@Value("${juncan.bookings.cancellation.free-hours:24}") int freeHours,
            @Value("${juncan.bookings.cancellation.late-fee-percent:20}") BigDecimal lateFeePercent) {
        if (lateFeePercent.signum() < 0 || lateFeePercent.compareTo(BigDecimal.valueOf(100)) > 0) {
            throw new IllegalArgumentException("La penalización por cancelación tiene que estar entre 0 y 100 %");
        }
        this.freeHours = freeHours;
        this.lateFeePercent = lateFeePercent;
    }

    /** Hasta cuándo puede cancelar gratis el cargador. */
    public OffsetDateTime freeUntil(OffsetDateTime pickupFrom) {
        return pickupFrom.minus(Duration.ofHours(freeHours));
    }

    /** Penalización en céntimos si se cancela en {@code now}. */
    public int feeCents(int priceCents, OffsetDateTime pickupFrom, boolean byCarrier, OffsetDateTime now) {
        if (byCarrier || now.isBefore(freeUntil(pickupFrom))) {
            return 0;
        }
        return BigDecimal.valueOf(priceCents).multiply(lateFeePercent)
                .divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP).intValueExact();
    }
}
