package logistica.juncan.bookings;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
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
}
