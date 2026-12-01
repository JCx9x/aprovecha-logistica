package logistica.juncan.backoffice;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Map;
import logistica.juncan.backoffice.BackofficeDtos.PilotMetricsResponse;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Consultas de solo lectura para las métricas del piloto (E12-1). Excepción a la regla de no
 * leer tablas de otro módulo: son agregados de informe sobre viajes, mercancías, coincidencias y
 * reservas que no tienen sentido como métodos de cada servicio.
 *
 * <p>El corredor filtra por texto (sin distinguir mayúsculas) en las direcciones: de la mercancía
 * (recogida o entrega) para mercancías, coincidencias y reservas, y de cualquier parada para los
 * viajes.
 */
@Component
class PilotMetricsQueries {

    private static final String SHIPMENT_IN_CORRIDOR =
            "(:corridor is null or s.pickup_address ilike :corridor or s.dropoff_address ilike :corridor)";

    private final NamedParameterJdbcTemplate jdbc;

    PilotMetricsQueries(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    PilotMetricsResponse metrics(LocalDate from, LocalDate to, String corridor) {
        MapSqlParameterSource p = new MapSqlParameterSource()
                .addValue("from", from.atStartOfDay().atOffset(ZoneOffset.UTC), java.sql.Types.TIMESTAMP_WITH_TIMEZONE)
                .addValue("to", to.plusDays(1).atStartOfDay().atOffset(ZoneOffset.UTC),
                        java.sql.Types.TIMESTAMP_WITH_TIMEZONE)
                .addValue("corridor", corridor == null ? null : "%" + corridor + "%", java.sql.Types.VARCHAR);

        long trips = count("""
                select count(*) from trips t
                where t.status <> 'draft' and t.created_at >= :from and t.created_at < :to
                  and (:corridor is null or exists (select 1 from trip_stops ts
                       where ts.trip_id = t.id and ts.address ilike :corridor))""", p);
        long shipments = count("""
                select count(*) from shipments s
                where s.status <> 'draft' and s.created_at >= :from and s.created_at < :to and """
                + SHIPMENT_IN_CORRIDOR, p);
        Map<String, Object> m = jdbc.queryForMap("""
                select count(*) as total, count(*) filter (where m.origin = 'manual') as manual
                from matches m join shipments s on s.id = m.shipment_id
                where m.created_at >= :from and m.created_at < :to and """ + SHIPMENT_IN_CORRIDOR, p);
        Map<String, Object> b = jdbc.queryForMap("""
                select count(*) filter (where b.status <> 'cancelled') as active,
                       count(*) filter (where b.status = 'cancelled') as cancelled,
                       count(*) filter (where b.status in ('delivered','closed')) as delivered,
                       avg(b.price_cents) filter (where b.status <> 'cancelled') as avg_price,
                       avg(b.price_cents::numeric / nullif(s.total_positions, 0))
                           filter (where b.status <> 'cancelled') as avg_pallet,
                       avg(extract(epoch from (b.confirmed_at - s.created_at)) / 3600)
                           filter (where b.status <> 'cancelled') as avg_hours
                from bookings b join shipments s on s.id = b.shipment_id
                where b.confirmed_at >= :from and b.confirmed_at < :to and """ + SHIPMENT_IN_CORRIDOR, p);
        long openIncidents = count("""
                select count(*) from incidents i join bookings b on b.id = i.booking_id
                join shipments s on s.id = b.shipment_id
                where i.resolved_at is null and """ + SHIPMENT_IN_CORRIDOR, p);

        long matches = number(m.get("total")).longValue();
        long active = number(b.get("active")).longValue();
        return new PilotMetricsResponse(from, to, corridor, trips, shipments, matches,
                number(m.get("manual")).longValue(), active, number(b.get("cancelled")).longValue(),
                number(b.get("delivered")).longValue(),
                matches == 0 ? null : BigDecimal.valueOf(active).divide(BigDecimal.valueOf(matches), 4,
                        RoundingMode.HALF_UP),
                cents(b.get("avg_price")), cents(b.get("avg_pallet")),
                b.get("avg_hours") == null ? null
                        : new BigDecimal(b.get("avg_hours").toString()).setScale(1, RoundingMode.HALF_UP),
                openIncidents);
    }

    private long count(String sql, MapSqlParameterSource p) {
        Long n = jdbc.queryForObject(sql, p, Long.class);
        return n == null ? 0 : n;
    }

    private static Number number(Object value) {
        return value == null ? 0 : (Number) value;
    }

    private static Integer cents(Object value) {
        return value == null ? null
                : new BigDecimal(value.toString()).setScale(0, RoundingMode.HALF_UP).intValueExact();
    }

}
