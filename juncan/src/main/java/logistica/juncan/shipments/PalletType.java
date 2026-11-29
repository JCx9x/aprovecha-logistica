package logistica.juncan.shipments;

import com.fasterxml.jackson.annotation.JsonValue;
import jakarta.persistence.EnumeratedValue;

/** Tipo de palé de una línea de mercancía (enum {@code pallet_type}). */
public enum PalletType {
    EURO("euro"),
    AMERICAN("american"),
    OTHER("other");

    @EnumeratedValue
    @JsonValue
    private final String value;

    PalletType(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }
}
