package logistica.juncan.matching;

import logistica.juncan.bookings.BookingService;
import logistica.juncan.bookings.BookingStatus;
import logistica.juncan.bookings.BookingStatusChanged;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Al cancelarse una reserva (E9-4), su coincidencia pasa a {@code rejected} en la misma
 * transacción: la mercancía vuelve a estar abierta y no debe aparecer como casada con ese viaje.
 */
@Component
class BookingCancelledListener {

    private final BookingService bookings;
    private final MatchRepository matches;

    BookingCancelledListener(BookingService bookings, MatchRepository matches) {
        this.bookings = bookings;
        this.matches = matches;
    }

    @EventListener
    void onStatusChanged(BookingStatusChanged event) {
        if (event.to() == BookingStatus.CANCELLED) {
            matches.findById(bookings.getInternal(event.bookingId()).getMatchId()).ifPresent(Match::reject);
        }
    }
}
