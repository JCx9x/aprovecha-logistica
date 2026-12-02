package logistica.juncan.bookings;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Borra cada cierto tiempo las posiciones GPS cuyo plazo de conservación ha pasado
 * ({@link TrackingService#purgeExpired}). El plazo es un ajuste del operador
 * ({@code trackingRetentionDays}).
 */
@Component
public class TrackingPurgeScheduler {

    private static final Logger log = LoggerFactory.getLogger(TrackingPurgeScheduler.class);

    private final TrackingService tracking;

    TrackingPurgeScheduler(TrackingService tracking) {
        this.tracking = tracking;
    }

    @Scheduled(fixedDelayString = "${juncan.tracking.purge-interval:PT1H}",
            initialDelayString = "${juncan.tracking.purge-interval:PT1H}")
    void run() {
        purgeDue(OffsetDateTime.now(ZoneOffset.UTC));
    }

    /** Purga lo que toca a fecha de {@code now}; devuelve cuántas sesiones purgó. */
    public int purgeDue(OffsetDateTime now) {
        int purged = tracking.purgeExpired(now);
        if (purged > 0) {
            log.info("Borradas las posiciones GPS de {} sesiones de seguimiento", purged);
        }
        return purged;
    }
}
