package logistica.juncan.organizations;

import com.fasterxml.jackson.annotation.JsonValue;
import jakarta.persistence.EnumeratedValue;

/** Rol de un usuario dentro de una empresa (enum {@code member_role}). */
public enum MemberRole {
    OWNER("owner"),
    DISPATCHER("dispatcher"),
    DRIVER("driver"),
    SHIPPER_USER("shipper_user");

    @EnumeratedValue
    @JsonValue
    private final String value;

    MemberRole(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }
}
