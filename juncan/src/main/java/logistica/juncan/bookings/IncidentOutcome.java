package logistica.juncan.bookings;

import com.fasterxml.jackson.annotation.JsonValue;
import jakarta.persistence.EnumeratedValue;

/**
 * Decisión del operador al resolver una incidencia ({@code incidents.outcome}):
 * {@code release} deja seguir el cobro del transportista (se transfiere si la reserva ya está
 * entregada) y {@code refund} reembolsa al cargador el importe completo.
 */
public enum IncidentOutcome {
    RELEASE("release"),
    REFUND("refund");

    @EnumeratedValue
    @JsonValue
    private final String value;

    IncidentOutcome(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }
}
