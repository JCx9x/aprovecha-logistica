package logistica.juncan.bookings;

import com.fasterxml.jackson.annotation.JsonValue;
import jakarta.persistence.EnumeratedValue;

/**
 * Estado de una reserva (enum {@code booking_status}):
 * {@code confirmed → paid → picked_up → in_transit → delivered → closed}, con salida a
 * {@code incident} o {@code cancelled}. Hoy solo se crea en {@code confirmed}; el resto llega
 * con el cobro (E9-2) y la operación (E11).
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
}
