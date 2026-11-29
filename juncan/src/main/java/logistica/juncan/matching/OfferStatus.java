package logistica.juncan.matching;

import com.fasterxml.jackson.annotation.JsonValue;
import jakarta.persistence.EnumeratedValue;

/**
 * Estado de una oferta (enum {@code offer_status}). Solo {@code pending} admite cambios: pasa a
 * {@code accepted} o {@code rejected} por la otra parte, a {@code countered} cuando la otra parte
 * contraoferta, a {@code withdrawn} si la retira quien la hizo y a {@code expired} al caducar.
 */
public enum OfferStatus {
    PENDING("pending"),
    COUNTERED("countered"),
    ACCEPTED("accepted"),
    REJECTED("rejected"),
    EXPIRED("expired"),
    WITHDRAWN("withdrawn");

    @EnumeratedValue
    @JsonValue
    private final String value;

    OfferStatus(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }
}
