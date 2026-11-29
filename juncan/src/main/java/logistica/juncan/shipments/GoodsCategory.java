package logistica.juncan.shipments;

import com.fasterxml.jackson.annotation.JsonValue;
import jakarta.persistence.EnumeratedValue;

/** Categoría de mercancía. En el MVP solo carga general paletizada (enum {@code goods_category}). */
public enum GoodsCategory {
    GENERAL_PALLETISED("general_palletised");

    @EnumeratedValue
    @JsonValue
    private final String value;

    GoodsCategory(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }
}
