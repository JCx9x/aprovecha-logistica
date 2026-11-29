package logistica.juncan.matching;

import com.fasterxml.jackson.annotation.JsonValue;
import jakarta.persistence.EnumeratedValue;

/** Origen de una coincidencia: motor automático u operador (enum {@code match_origin}). */
public enum MatchOrigin {
    AUTO("auto"),
    MANUAL("manual");

    @EnumeratedValue
    @JsonValue
    private final String value;

    MatchOrigin(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }
}
