package logistica.juncan.bookings;

import com.fasterxml.jackson.annotation.JsonValue;
import jakarta.persistence.EnumeratedValue;

/** Tipo de incidencia ({@code incidents.kind}, texto con {@code check}). */
public enum IncidentKind {
    DELAY("delay", "Retraso"),
    DAMAGE("damage", "Daños en la mercancía"),
    MISSING("missing", "Falta mercancía"),
    NO_SHOW("no_show", "No se presentó"),
    OTHER("other", "Otra");

    @EnumeratedValue
    @JsonValue
    private final String value;
    private final String label;

    IncidentKind(String value, String label) {
        this.value = value;
        this.label = label;
    }

    public String value() {
        return value;
    }

    /** Nombre en español para el historial de la reserva. */
    public String label() {
        return label;
    }
}
