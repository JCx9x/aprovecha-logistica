package logistica.juncan.matching;

import com.fasterxml.jackson.annotation.JsonValue;
import jakarta.persistence.EnumeratedValue;

/** Estado de una coincidencia: suggested → contacted → negotiating → accepted, o rejected / expired (enum {@code match_status}). */
public enum MatchStatus {
    SUGGESTED("suggested"),
    CONTACTED("contacted"),
    NEGOTIATING("negotiating"),
    ACCEPTED("accepted"),
    REJECTED("rejected"),
    EXPIRED("expired");

    @EnumeratedValue
    @JsonValue
    private final String value;

    MatchStatus(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }

    public static MatchStatus fromValue(String value) {
        for (MatchStatus s : values()) {
            if (s.value.equals(value)) return s;
        }
        throw new IllegalArgumentException("Estado de coincidencia desconocido: " + value);
    }
}
