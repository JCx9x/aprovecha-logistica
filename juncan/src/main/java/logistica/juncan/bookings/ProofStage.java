package logistica.juncan.bookings;

import com.fasterxml.jackson.annotation.JsonValue;
import jakarta.persistence.EnumeratedValue;

/** Momento de una prueba de la operación ({@code delivery_proofs.stage}): recogida o entrega. */
public enum ProofStage {
    PICKUP("pickup"),
    DROPOFF("dropoff");

    @EnumeratedValue
    @JsonValue
    private final String value;

    ProofStage(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }
}
