package logistica.juncan.organizations;

import com.fasterxml.jackson.annotation.JsonValue;
import jakarta.persistence.EnumeratedValue;

/** Tipo de empresa. Se corresponde con el enum {@code org_kind} de PostgreSQL. */
public enum OrgKind {
    CARRIER("carrier"),
    SHIPPER("shipper"),
    BOTH("both");

    @EnumeratedValue
    @JsonValue
    private final String value;

    OrgKind(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }
}
