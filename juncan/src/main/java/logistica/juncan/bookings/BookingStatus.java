package logistica.juncan.bookings;

import com.fasterxml.jackson.annotation.JsonValue;
import jakarta.persistence.EnumeratedValue;

/**
 * Estado de una reserva (enum {@code booking_status}):
 * {@code confirmed → paid → picked_up → in_transit → delivered → closed}, con salida a
 * {@code incident} o {@code cancelled}. Hoy se usan {@code confirmed} (al aceptar la oferta),
 * {@code paid} (pago del cargador recibido en Stripe, E9-2), {@code picked_up} y {@code delivered}
 * (pruebas de recogida y entrega, E11-3) y {@code cancelled} (cancelación antes de la recogida,
 * E9-4). {@code in_transit} y {@code closed} llegarán con el resto de la operación.
 * {@code incident} no se usa: una incidencia (E11-4) va en paralelo y no detiene la operación (un
 * retraso no impide entregar); lo que retiene es el pago.
 */
public enum BookingStatus {
    CONFIRMED("confirmed"),
    PAID("paid"),
    PICKED_UP("picked_up"),
    IN_TRANSIT("in_transit"),
    DELIVERED("delivered"),
    CLOSED("closed"),
    INCIDENT("incident"),
    CANCELLED("cancelled");

    @EnumeratedValue
    @JsonValue
    private final String value;

    BookingStatus(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }

    public static BookingStatus fromValue(String value) {
        for (BookingStatus s : values()) {
            if (s.value.equals(value)) return s;
        }
        throw new IllegalArgumentException("Estado de reserva desconocido: " + value);
    }

    /** Transiciones que hace hoy la operación. Sin cobro (Stripe sin configurar o pago pendiente), la recogida se admite desde {@code confirmed}. */
    public boolean canChangeTo(BookingStatus target) {
        return switch (target) {
            case PAID -> this == CONFIRMED;
            case PICKED_UP -> this == CONFIRMED || this == PAID;
            case DELIVERED -> this == PICKED_UP || this == IN_TRANSIT;
            // Solo antes de la recogida; con la mercancía en el camión, se abre una incidencia
            case CANCELLED -> this == CONFIRMED || this == PAID;
            default -> false;
        };
    }

    /** La reserva sigue viva: ni cancelada ni cerrada. */
    public boolean isActive() {
        return this != CANCELLED && this != CLOSED;
    }

    /** La mercancía va en el camión: hay recogida y aún no hay entrega. */
    public boolean isOnBoard() {
        return this == PICKED_UP || this == IN_TRANSIT;
    }
}
