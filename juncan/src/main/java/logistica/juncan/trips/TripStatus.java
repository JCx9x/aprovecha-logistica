package logistica.juncan.trips;

import com.fasterxml.jackson.annotation.JsonValue;
import jakarta.persistence.EnumeratedValue;
import java.util.Set;

/**
 * Estado de un viaje (enum {@code trip_status}):
 * {@code draft → published → in_progress → completed}, o {@code cancelled} desde cualquier
 * estado no terminal.
 */
public enum TripStatus {
    DRAFT("draft"),
    PUBLISHED("published"),
    IN_PROGRESS("in_progress"),
    COMPLETED("completed"),
    CANCELLED("cancelled");

    @EnumeratedValue
    @JsonValue
    private final String value;

    TripStatus(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }

    public static TripStatus fromValue(String value) {
        for (TripStatus s : values()) {
            if (s.value.equals(value)) return s;
        }
        throw new IllegalArgumentException("Estado de viaje desconocido: " + value);
    }

    public boolean canChangeTo(TripStatus target) {
        return switch (this) {
            case DRAFT -> Set.of(PUBLISHED, CANCELLED).contains(target);
            case PUBLISHED -> Set.of(IN_PROGRESS, CANCELLED).contains(target);
            case IN_PROGRESS -> Set.of(COMPLETED, CANCELLED).contains(target);
            case COMPLETED, CANCELLED -> false;
        };
    }

    /** Estados en los que el viaje puede recibir mercancía (los que mira el matching). */
    public boolean isOpenForMatching() {
        return this == PUBLISHED || this == IN_PROGRESS;
    }
}
