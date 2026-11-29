package logistica.juncan.trips;

import com.fasterxml.jackson.annotation.JsonValue;
import jakarta.persistence.EnumeratedValue;

/** Tipo de parada de un viaje (enum {@code stop_kind}). */
public enum StopKind {
    ORIGIN("origin"),
    PICKUP("pickup"),
    DROPOFF("dropoff"),
    DESTINATION("destination"),
    OWN_STOP("own_stop");

    @EnumeratedValue
    @JsonValue
    private final String value;

    StopKind(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }
}
