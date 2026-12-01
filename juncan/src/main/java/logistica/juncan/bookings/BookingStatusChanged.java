package logistica.juncan.bookings;

import java.util.UUID;

/**
 * Cambio de estado de una reserva, publicado dentro de la transacción del cambio
 * ({@link BookingService#changeStatus}). Otros módulos (p. ej. el cobro, al llegar a
 * {@code delivered}) lo escuchan con {@code @TransactionalEventListener(AFTER_COMMIT)}.
 */
public record BookingStatusChanged(UUID bookingId, BookingStatus from, BookingStatus to) {
}
