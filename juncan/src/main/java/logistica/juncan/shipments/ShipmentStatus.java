package logistica.juncan.shipments;

import com.fasterxml.jackson.annotation.JsonValue;
import jakarta.persistence.EnumeratedValue;

/**
 * Estado de una mercancía (enum {@code shipment_status}):
 * {@code draft → open → matched → booked → delivered}, o {@code expired} / {@code cancelled}.
 */
public enum ShipmentStatus {
    DRAFT("draft"),
    OPEN("open"),
    MATCHED("matched"),
    BOOKED("booked"),
    DELIVERED("delivered"),
    EXPIRED("expired"),
    CANCELLED("cancelled");

    @EnumeratedValue
    @JsonValue
    private final String value;

    ShipmentStatus(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }

    public static ShipmentStatus fromValue(String value) {
        for (ShipmentStatus s : values()) {
            if (s.value.equals(value)) return s;
        }
        throw new IllegalArgumentException("Estado de mercancía desconocido: " + value);
    }

    /** Transiciones que se piden por la API; matched, booked y delivered las pone el sistema. */
    public boolean canChangeTo(ShipmentStatus target) {
        return switch (target) {
            // booked → open: se canceló la reserva (E9-4) y la mercancía se puede volver a casar
            case OPEN -> this == DRAFT || this == BOOKED;
            case CANCELLED -> this == DRAFT || this == OPEN || this == MATCHED;
            case MATCHED -> this == OPEN;
            case BOOKED -> this == OPEN || this == MATCHED;
            case DELIVERED -> this == BOOKED;
            default -> false;
        };
    }
}
