package logistica.juncan.bookings;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.OffsetDateTime;

/**
 * Política de cancelación de una reserva (E9-4), siempre antes de la recogida:
 * <ul>
 *   <li>Si cancela el <b>transportista</b>, el cargador recupera todo lo pagado.</li>
 *   <li>Si cancela el <b>cargador</b> con al menos {@code freeHours} horas de antelación sobre el
 *       inicio de la ventana de recogida, también recupera todo.</li>
 *   <li>Si el cargador cancela más tarde, se queda sin {@code lateFeePercent} % del precio, que
 *       se transfiere al transportista como compensación (la plataforma no cobra comisión).</li>
 * </ul>
 * Los dos valores son ajustes del operador ({@code SettingsService#cancellationPolicy}).
 */
public record CancellationPolicy(int freeHours, BigDecimal lateFeePercent) {

    public CancellationPolicy {
        if (freeHours < 0) {
            throw new IllegalArgumentException("El plazo de cancelación gratuita no puede ser negativo");
        }
        if (lateFeePercent.signum() < 0 || lateFeePercent.compareTo(BigDecimal.valueOf(100)) > 0) {
            throw new IllegalArgumentException("La penalización por cancelación tiene que estar entre 0 y 100 %");
        }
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
