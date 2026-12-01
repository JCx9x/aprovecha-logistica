package logistica.juncan.bookings;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface IncidentRepository extends JpaRepository<Incident, UUID> {

    List<Incident> findByBookingIdOrderByCreatedAtAsc(UUID bookingId);

    /** Incidencias abiertas (las más antiguas primero) o todas (las más recientes primero). */
    @Query("select i from Incident i where i.resolvedAt is null order by i.createdAt asc")
    List<Incident> findOpen();

    @Query("select i from Incident i order by i.createdAt desc limit 200")
    List<Incident> findRecent();

    @Query("""
            select count(i) > 0 from Incident i
            where i.bookingId = :bookingId and i.resolvedAt is null and i.blocksPayout = true
            """)
    boolean existsBlocking(@Param("bookingId") UUID bookingId);

    @Query("""
            select count(i) > 0 from Incident i
            where i.bookingId = :bookingId and i.outcome = logistica.juncan.bookings.IncidentOutcome.REFUND
            """)
    boolean existsRefundDecision(@Param("bookingId") UUID bookingId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Incident i where i.id = :id")
    Optional<Incident> findByIdForUpdate(@Param("id") UUID id);
}
