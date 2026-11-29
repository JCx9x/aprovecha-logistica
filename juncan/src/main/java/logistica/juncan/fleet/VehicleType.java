package logistica.juncan.fleet;

import com.fasterxml.jackson.annotation.JsonValue;
import jakarta.persistence.EnumeratedValue;

/** Tipo de vehículo (enum {@code vehicle_type}). En el MVP solo tráiler de lona. */
public enum VehicleType {
    CURTAINSIDER("curtainsider");

    @EnumeratedValue
    @JsonValue
    private final String value;

    VehicleType(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }
}
