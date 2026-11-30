package logistica.juncan.bookings;

import com.fasterxml.jackson.annotation.JsonValue;
import jakarta.persistence.EnumeratedValue;

/**
 * Estado de una reserva (enum {@code booking_status}):
 * {@code confirmed → paid → picked_up → in_transit → delivered → closed}, con salida a
 * {@code incident} o {@code cancelled}. Hoy se usan {@code confirmed} (al aceptar la oferta),
 * {@code picked_up} y {@code delivered} (pruebas de recogida y entrega, E11-3); {@code paid} llega
 * con el cobro (E9-2) y {@code in_transit}, {@code closed}, {@code incident} y {@code cancelled}
 * con el resto de la operación.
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

    /** Transiciones que hace hoy la operación. Sin cobro, la recogida se admite desde {@code confirmed}. */
    public boolean canChangeTo(BookingStatus target) {
        return switch (target) {
            case PICKED_UP -> this == CONFIRMED || this == PAID;
            case DELIVERED -> this == PICKED_UP || this == IN_TRANSIT;
            default -> false;
        };
    }

    /** La mercancía va en el camión: hay recogida y aún no hay entrega. */
    public boolean isOnBoard() {
        return this == PICKED_UP || this == IN_TRANSIT;
    }
}
