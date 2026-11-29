package logistica.juncan.matching;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MatchRepository extends JpaRepository<Match, UUID> {

    @Query("select m from Match m where m.shipmentId = :shipmentId order by m.score desc nulls last, m.createdAt")
    List<Match> findByShipment(@Param("shipmentId") UUID shipmentId);

    @Query("select m from Match m where m.tripId = :tripId order by m.score desc nulls last, m.createdAt")
    List<Match> findByTrip(@Param("tripId") UUID tripId);

    Optional<Match> findByTripIdAndShipmentId(UUID tripId, UUID shipmentId);

    /** Coincidencias en las que la empresa es parte, por su viaje o por su mercancía. */
    @Query(value = """
            select m.* from matches m
            join trips t on t.id = m.trip_id
            join shipments s on s.id = m.shipment_id
            where (t.org_id = :orgId or s.org_id = :orgId)
              and (cast(:status as text) is null or m.status = cast(cast(:status as text) as match_status))
            order by m.created_at desc
            """, nativeQuery = true)
    List<Match> findByParty(@Param("orgId") UUID orgId, @Param("status") String status);

    /** Bloquea la coincidencia mientras se negocia, para no tener dos ofertas pendientes a la vez. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from Match m where m.id = :id")
    Optional<Match> findByIdForUpdate(@Param("id") UUID id);

    /**
     * Candidatos para una mercancía: prefiltro espacial de {@code candidate_trips} (ruta cerca de
     * recogida y entrega, en orden y en fecha) más los tramos afectados, el desvío estimado y la
     * capacidad libre mínima en esos tramos. Excluye viajes de la propia empresa.
     *
     * <p>Los tramos se deducen comparando la posición relativa sobre la ruta
     * ({@code ST_LineLocatePoint}) de las paradas con la de la recogida y la entrega. El desvío es
     * una estimación (ida y vuelta en línea recta desde la ruta) hasta tener Amazon Location (E7-1).
     */
    @Query(value = """
            with s as (select * from shipments where id = :shipmentId),
            c as (
              select ct.trip_id, ct.pickup_frac, ct.dropoff_frac, t.max_detour_km,
                     round(2 * (ST_Distance(t.route, s.pickup_location)
                              + ST_Distance(t.route, s.dropoff_location)))::int as detour_m
              from candidate_trips(:shipmentId, :radiusM) ct
              join trips t on t.id = ct.trip_id
              cross join s
              where t.org_id <> s.org_id
            ),
            i as (
              select c.*,
                (select count(*) from trip_stops st join trips t on t.id = st.trip_id
                  where st.trip_id = c.trip_id
                    and ST_LineLocatePoint(t.route::geometry, st.location::geometry) <= c.pickup_frac + 1e-9) - 1
                  as from_idx,
                (select count(*) from trip_stops st join trips t on t.id = st.trip_id
                  where st.trip_id = c.trip_id
                    and ST_LineLocatePoint(t.route::geometry, st.location::geometry) < c.dropoff_frac - 1e-9) - 1
                  as to_idx
              from c
            )
            select i.trip_id as tripId, i.from_idx::int as fromLegIdx, i.to_idx::int as toLegIdx,
                   i.detour_m as detourM, i.max_detour_km as maxDetourKm
            from i cross join s
            where i.from_idx >= 0 and i.to_idx >= i.from_idx
              and i.detour_m <= i.max_detour_km * 1000
              and exists (
                select 1 from trip_legs l
                where l.trip_id = i.trip_id and l.idx between i.from_idx and i.to_idx
                having min(l.free_positions) >= s.total_positions
                   and min(l.free_weight_kg) >= s.total_weight_kg
                   and min(l.free_volume_m3) >= s.total_volume_m3)
            order by i.detour_m
            """, nativeQuery = true)
    List<Candidate> findCandidates(@Param("shipmentId") UUID shipmentId, @Param("radiusM") int radiusM);

    interface Candidate {
        UUID getTripId();
        int getFromLegIdx();
        int getToLegIdx();
        int getDetourM();
        int getMaxDetourKm();
    }
}
