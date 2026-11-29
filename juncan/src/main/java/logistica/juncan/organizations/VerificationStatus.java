package logistica.juncan.organizations;

import com.fasterxml.jackson.annotation.JsonValue;
import jakarta.persistence.EnumeratedValue;
import java.util.Arrays;
import logistica.juncan.shared.BusinessRuleException;

/** Estado de verificación. Se corresponde con el enum {@code verification_st} de PostgreSQL. */
public enum VerificationStatus {
    PENDING("pending"),
    VERIFIED("verified"),
    REJECTED("rejected"),
    EXPIRED("expired");

    @EnumeratedValue
    @JsonValue
    private final String value;

    VerificationStatus(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }

    public static VerificationStatus valuesByValue(String value) {
        return Arrays.stream(values())
                .filter(status -> status.value.equalsIgnoreCase(value))
                .findFirst()
                .orElseThrow(() -> new BusinessRuleException("Estado de verificación no válido: " + value));
    }
}
