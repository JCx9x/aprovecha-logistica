package logistica.juncan.verification;

import com.fasterxml.jackson.annotation.JsonValue;
import java.util.Arrays;
import logistica.juncan.shared.BusinessRuleException;

/** Documentos que debe aportar una empresa transportista para operar. */
public enum VerificationDocumentType {
    TAX_ID("tax_id", "CIF/NIF"),
    TRANSPORT_LICENCE("transport_licence", "Tarjeta de transporte"),
    GOODS_INSURANCE("goods_insurance", "Seguro de mercancías"),
    DRIVER_ID("driver_id", "DNI del conductor");

    @JsonValue
    private final String value;
    private final String label;

    VerificationDocumentType(String value, String label) {
        this.value = value;
        this.label = label;
    }

    public String value() {
        return value;
    }

    public String label() {
        return label;
    }

    public boolean isCarrierDocument() {
        return this != DRIVER_ID;
    }

    public static VerificationDocumentType fromValue(String value) {
        return Arrays.stream(values())
                .filter(type -> type.value.equalsIgnoreCase(value))
                .findFirst()
                .orElseThrow(() -> new BusinessRuleException(
                        "Tipo de documento no válido. Usa tax_id, transport_licence o goods_insurance"));
    }
}
