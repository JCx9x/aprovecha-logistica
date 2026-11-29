package logistica.juncan.shipments;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Totales de una mercancía a partir de sus líneas (E4-1), con las simplificaciones del MVP:
 *
 * <ul>
 *   <li>Posiciones de suelo equivalentes a europalé (1.200 × 800 mm): cada línea ocupa
 *       {@code ceil(cantidad × largo × ancho / (1.200 × 800))}. Un europalé es 1; un americano
 *       (1.200 × 1.000), 1,25.</li>
 *   <li>Sin doble apilado aunque la línea sea apilable.</li>
 *   <li>Volumen en m³ redondeado a dos decimales hacia arriba.</li>
 * </ul>
 */
public record ShipmentTotals(int positions, int weightKg, BigDecimal volumeM3) {

    static final long EURO_PALLET_AREA_MM2 = 1200L * 800L;

    /** Tráiler de lona estándar (valores por defecto de {@code vehicles}) para los avisos. */
    static final int TRAILER_POSITIONS = 33;
    static final int TRAILER_PAYLOAD_KG = 24_000;
    static final BigDecimal TRAILER_VOLUME_M3 = new BigDecimal("89.96");

    public static ShipmentTotals of(List<ShipmentItem> items) {
        int positions = 0;
        int weight = 0;
        BigDecimal volume = BigDecimal.ZERO;
        for (ShipmentItem i : items) {
            long area = (long) i.getQuantity() * i.getLengthMm() * i.getWidthMm();
            positions += (int) ((area + EURO_PALLET_AREA_MM2 - 1) / EURO_PALLET_AREA_MM2);
            weight += i.getWeightKg();
            volume = volume.add(BigDecimal.valueOf(area).multiply(BigDecimal.valueOf(i.getHeightMm())));
        }
        return new ShipmentTotals(positions, weight,
                volume.divide(BigDecimal.valueOf(1_000_000_000L), 2, RoundingMode.CEILING));
    }

    /** Avisos si la mercancía no cabe en un tráiler de lona estándar. No impiden publicarla. */
    public static List<String> warnings(int positions, int weightKg, BigDecimal volumeM3) {
        List<String> warnings = new ArrayList<>();
        if (positions > TRAILER_POSITIONS) {
            warnings.add("Ocupa %d posiciones de palé y un tráiler de lona admite %d"
                    .formatted(positions, TRAILER_POSITIONS));
        }
        if (weightKg > TRAILER_PAYLOAD_KG) {
            warnings.add("Pesa %d kg y la carga útil habitual de un tráiler es de %d kg"
                    .formatted(weightKg, TRAILER_PAYLOAD_KG));
        }
        if (volumeM3.compareTo(TRAILER_VOLUME_M3) > 0) {
            warnings.add("Ocupa %s m³ y un tráiler de lona tiene unos %s m³"
                    .formatted(volumeM3.toPlainString(), TRAILER_VOLUME_M3.toPlainString()));
        }
        return warnings;
    }
}
