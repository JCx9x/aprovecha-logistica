package logistica.juncan.trips;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TripRepository extends JpaRepository<Trip, UUID> {

    @EntityGraph(attributePaths = "stops")
    List<Trip> findByOrgIdOrderByDepartureAtDesc(UUID orgId);

    @EntityGraph(attributePaths = "stops")
    List<Trip> findByOrgIdAndStatusOrderByDepartureAtDesc(UUID orgId, TripStatus status);

    @EntityGraph(attributePaths = "stops")
    List<Trip> findByIdIn(Collection<UUID> ids);

    /** Viajes de todas las empresas en esos estados, por fecha de salida (backoffice, E5-1). */
    @EntityGraph(attributePaths = "stops")
    List<Trip> findByStatusInOrderByDepartureAt(Collection<TripStatus> statuses);

    // Solo "stops": traer también "loads" en el mismo join duplica las paradas (lista) cuando hay
    // más de una carga. TripService inicializa las cargas aparte.
    @EntityGraph(attributePaths = "stops")
    List<Trip> findByDriverIdAndStatusInOrderByDepartureAt(UUID driverId, Collection<TripStatus> statuses);

    // Solo "stops": traer también "loads" en el mismo join duplica las paradas (lista) cuando hay
    // más de una carga. TripService inicializa las cargas aparte.
    @EntityGraph(attributePaths = "stops")
    Optional<Trip> findByIdAndOrgId(UUID id, UUID orgId);

    /** Longitud geodésica de la ruta en metros, calculada por PostGIS. */
    @Modifying(flushAutomatically = true, clearAutomatically = false)
    @Query(value = "update trips set route_length_m = round(ST_Length(route))::int where id = :id",
            nativeQuery = true)
    void updateRouteLength(@Param("id") UUID id);
}
