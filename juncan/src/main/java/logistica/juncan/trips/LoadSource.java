package logistica.juncan.trips;

import com.fasterxml.jackson.annotation.JsonValue;
import jakarta.persistence.EnumeratedValue;

/** Origen de una carga a bordo: propia del transportista o de una reserva (enum {@code load_source}). */
public enum LoadSource {
    OWN("own"),
    BOOKING("booking");

    @EnumeratedValue
    @JsonValue
    private final String value;

    LoadSource(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }
}
