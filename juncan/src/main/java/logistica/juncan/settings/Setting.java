package logistica.juncan.settings;

import java.math.BigDecimal;

/**
 * Ajustes de la plataforma que el operador puede cambiar en caliente desde el backoffice. Cada
 * uno tiene su propiedad de {@code application.properties} como valor por defecto, un rango
 * permitido y si admite decimales (los porcentajes, con dos como máximo).
 */
public enum Setting {
    BOOKING_FEE_PERCENT("La comisión de la plataforma", "bookingFeePercent",
            "juncan.bookings.platform-fee-percent", "5", "0", "50", true),
    CANCELLATION_FREE_HOURS("El plazo de cancelación gratuita", "cancellationFreeHours",
            "juncan.bookings.cancellation.free-hours", "24", "0", "720", false),
    CANCELLATION_LATE_FEE_PERCENT("La penalización por cancelación tardía", "cancellationLateFeePercent",
            "juncan.bookings.cancellation.late-fee-percent", "20", "0", "100", true),
    PAYOUT_DELAY_HOURS("El retraso del pago al transportista", "payoutDelayHours",
            "juncan.payments.payout-delay-hours", "24", "0", "720", false),
    PRICING_COST_PER_KM_CENTS("El coste por km", "pricingCostPerKmCents",
            "juncan.pricing.cost-per-km-cents", "179", "1", "10000", false),
    PRICING_MARGIN_PERCENT("El margen del transportista", "pricingMarginPercent",
            "juncan.pricing.margin-percent", "10", "0", "100", true),
    PRICING_MINIMUM_CENTS("El precio mínimo", "pricingMinimumCents",
            "juncan.pricing.minimum-cents", "5000", "0", "1000000", false),
    TRACKING_RETENTION_DAYS("El plazo de conservación de las posiciones GPS", "trackingRetentionDays",
            "juncan.tracking.retention-days", "30", "1", "365", false);

    private final String label;
    private final String key;
    private final String property;
    private final String defaultValue;
    private final BigDecimal min;
    private final BigDecimal max;
    private final boolean decimal;

    Setting(String label, String key, String property, String defaultValue, String min, String max,
            boolean decimal) {
        this.label = label;
        this.key = key;
        this.property = property;
        this.defaultValue = defaultValue;
        this.min = new BigDecimal(min);
        this.max = new BigDecimal(max);
        this.decimal = decimal;
    }

    /** Nombre para los mensajes de error. */
    public String label() { return label; }
    /** Nombre en la API y clave en {@code platform_settings}. */
    public String key() { return key; }
    public String property() { return property; }
    public String defaultValue() { return defaultValue; }
    public BigDecimal min() { return min; }
    public BigDecimal max() { return max; }
    public boolean decimal() { return decimal; }

    public static Setting fromKey(String key) {
        for (Setting s : values()) {
            if (s.key.equals(key)) {
                return s;
            }
        }
        return null;
    }
}
