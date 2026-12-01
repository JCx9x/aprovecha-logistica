package logistica.juncan.bookings;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BookingRepository extends JpaRepository<Booking, UUID> {

    /** Reservas en las que la empresa es transportista o cargador, de la más reciente a la más antigua. */
    @Query("""
            select b from Booking b
            where b.carrierOrgId = :orgId or b.shipperOrgId = :orgId
            order by b.confirmedAt desc
            """)
    List<Booking> findByParty(@Param("orgId") UUID orgId);

    Optional<Booking> findFirstByMatchIdOrderByConfirmedAtDesc(UUID matchId);

    /** Bloquea la reserva para que dos registros simultáneos de recogida o entrega no se pisen. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Booking b where b.id = :id")
    Optional<Booking> findByIdForUpdate(@Param("id") UUID id);
}
