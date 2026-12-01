package logistica.juncan.pricing;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public final class PricingDtos {

    private PricingDtos() {
    }

    /** Línea de la explicación: concepto, detalle legible y su importe en céntimos. */
    public record PriceLine(String concept, String detail, int cents) {
    }

    /**
     * Precio recomendado de una coincidencia (E8-1). {@code lines} explica el cálculo;
     * {@code floorApplied}: el resultado quedaba por debajo del suelo ({@code floorCents}, el del
     * viaje o el mínimo de la plataforma) y se recomienda el suelo. {@code tollsCents} es
     * {@code null} mientras no haya rutas reales. {@code estimated}: km en línea recta por un
     * factor de carretera.
     */
    public record PriceEstimateResponse(
            UUID id,
            UUID matchId,
            String formulaVersion,
            int recommendedCents,
            BigDecimal extraKm,
            int extraMin,
            BigDecimal carriedKm,
            BigDecimal spaceShare,
            BigDecimal weightShare,
            Integer tollsCents,
            int handlingCents,
            int floorCents,
            boolean floorApplied,
            boolean estimated,
            List<PriceLine> lines,
            OffsetDateTime createdAt) {
    }
}
