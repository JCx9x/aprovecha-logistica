package logistica.juncan.settings;

import jakarta.validation.constraints.NotEmpty;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

public final class SettingsDtos {

    private SettingsDtos() {
    }

    /**
     * Un ajuste: su valor efectivo, el de las propiedades ({@code defaultValue}), el rango y si lo
     * ha cambiado el operador ({@code updatedAt} no nulo).
     */
    public record SettingResponse(String key, BigDecimal value, BigDecimal defaultValue, BigDecimal min,
            BigDecimal max, boolean decimal, OffsetDateTime updatedAt) {
    }

    public record SettingsResponse(List<SettingResponse> settings) {
    }

    /** Valores nuevos por clave; {@code null} vuelve al valor por defecto. */
    public record UpdateSettingsRequest(@NotEmpty Map<String, BigDecimal> values) {
    }
}
