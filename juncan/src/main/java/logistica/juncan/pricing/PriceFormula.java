package logistica.juncan.pricing;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Fórmula del precio recomendado (E8-1), basada en coste y transparente (ver
 * docs/producto/analisis-viabilidad.md, sección de precio):
 *
 * <pre>
 * km extra   = desvío × factor de carretera
 * espacio    = máx(posiciones / posiciones del vehículo, kg / carga útil) × km con la carga × coste/km
 * desvío     = km extra × coste/km
 * manipulación = recogida + entrega
 * precio     = (espacio + desvío + manipulación) × (1 + margen), redondeado al euro,
 *              nunca por debajo del suelo (el del viaje o el mínimo de la plataforma)
 * </pre>
 *
 * Sin rutas reales (E6-1) el desvío y los km con la carga salen de la línea recta por el factor
 * de carretera, y no hay peajes. Cambiar la fórmula o sus parámetros por defecto exige subir
 * {@link #VERSION}: cada cálculo guarda la versión con la que se hizo.
 */
@Component
public class PriceFormula {

    public static final String VERSION = "coste-v1";

    /** Datos de la coincidencia que entran en la fórmula. */
    public record Input(double straightKm, double detourKm, int positions, int vehiclePositions, int weightKg,
            int payloadKg, Integer tripFloorCents) {
    }

    /** Una línea de la explicación del precio. */
    public record Line(String concept, String detail, int cents) {
    }

    public record Result(BigDecimal extraKm, int extraMin, BigDecimal carriedKm, BigDecimal spaceShare,
            BigDecimal weightShare, int handlingCents, int subtotalCents, int marginCents, int floorCents,
            boolean floorApplied, int recommendedCents, List<Line> lines) {
    }

    final int costPerKmCents;
    final BigDecimal roadFactor;
    final int handlingPerStopCents;
    final BigDecimal marginPercent;
    final int minimumCents;
    final int avgSpeedKmh;

    public PriceFormula(@Value("${juncan.pricing.cost-per-km-cents:179}") int costPerKmCents,
            @Value("${juncan.pricing.road-factor:1.25}") BigDecimal roadFactor,
            @Value("${juncan.pricing.handling-per-stop-cents:1500}") int handlingPerStopCents,
            @Value("${juncan.pricing.margin-percent:10}") BigDecimal marginPercent,
            @Value("${juncan.pricing.minimum-cents:5000}") int minimumCents,
            @Value("${juncan.pricing.avg-speed-kmh:70}") int avgSpeedKmh) {
        this.costPerKmCents = costPerKmCents;
        this.roadFactor = roadFactor;
        this.handlingPerStopCents = handlingPerStopCents;
        this.marginPercent = marginPercent;
        this.minimumCents = minimumCents;
        this.avgSpeedKmh = avgSpeedKmh;
    }

    public Result apply(Input in) {
        BigDecimal extraKm = km(in.detourKm());
        BigDecimal carriedKm = km(in.straightKm());
        int extraMin = BigDecimal.valueOf(60).multiply(extraKm)
                .divide(BigDecimal.valueOf(avgSpeedKmh), 0, RoundingMode.HALF_UP).intValue();
        BigDecimal spaceShare = share(in.positions(), in.vehiclePositions());
        BigDecimal weightShare = share(in.weightKg(), in.payloadKg());
        BigDecimal used = spaceShare.max(weightShare);

        int spaceCents = cents(used.multiply(carriedKm).multiply(BigDecimal.valueOf(costPerKmCents)));
        int detourCents = cents(extraKm.multiply(BigDecimal.valueOf(costPerKmCents)));
        int handlingCents = 2 * handlingPerStopCents;
        int subtotal = spaceCents + detourCents + handlingCents;
        int margin = cents(BigDecimal.valueOf(subtotal).multiply(marginPercent).divide(BigDecimal.valueOf(100)));
        int rounded = BigDecimal.valueOf(subtotal + margin).divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP)
                .intValue() * 100;
        int floor = Math.max(minimumCents, in.tripFloorCents() == null ? 0 : in.tripFloorCents());
        boolean floorApplied = rounded < floor;

        List<Line> lines = new ArrayList<>();
        lines.add(new Line("Espacio",
                "%s %% del tráiler (%s) durante %s km".formatted(percent(used),
                        used.equals(spaceShare) ? "%d de %d posiciones".formatted(in.positions(), in.vehiclePositions())
                                : "%d de %d kg".formatted(in.weightKg(), in.payloadKg()),
                        decimal(carriedKm)),
                spaceCents));
        lines.add(new Line("Desvío", "%s km extra (unos %d min)".formatted(decimal(extraKm), extraMin), detourCents));
        lines.add(new Line("Peajes", "Sin datos hasta tener rutas de camión", 0));
        lines.add(new Line("Carga y descarga", "Recogida y entrega", handlingCents));
        lines.add(new Line("Margen del transportista", "%s %%".formatted(decimal(marginPercent)), margin));
        return new Result(extraKm, extraMin, carriedKm, spaceShare, weightShare, handlingCents, subtotal, margin, floor,
                floorApplied, floorApplied ? floor : rounded, lines);
    }

    /** Parámetros de la fórmula, para guardarlos con cada cálculo. */
    public Map<String, Object> parameters() {
        return new TreeMap<>(Map.of("costPerKmCents", costPerKmCents, "roadFactor", roadFactor,
                "handlingPerStopCents", handlingPerStopCents, "marginPercent", marginPercent,
                "minimumCents", minimumCents, "avgSpeedKmh", avgSpeedKmh));
    }

    /** Huella de la versión y los parámetros: un cálculo guardado vale mientras no cambie. */
    public String key() {
        return VERSION + parameters();
    }

    private BigDecimal km(double straightKm) {
        return BigDecimal.valueOf(straightKm).multiply(roadFactor).setScale(1, RoundingMode.HALF_UP);
    }

    private static BigDecimal share(int part, int total) {
        if (total <= 0) return BigDecimal.ONE;
        return BigDecimal.valueOf(part).divide(BigDecimal.valueOf(total), 4, RoundingMode.HALF_UP).min(BigDecimal.ONE);
    }

    private static int cents(BigDecimal value) {
        return value.setScale(0, RoundingMode.HALF_UP).intValueExact();
    }

    private static String percent(BigDecimal share) {
        return decimal(share.multiply(BigDecimal.valueOf(100)).setScale(0, RoundingMode.HALF_UP));
    }

    private static String decimal(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString().replace('.', ',');
    }
}
