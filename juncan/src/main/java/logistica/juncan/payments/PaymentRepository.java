package logistica.juncan.payments;

import jakarta.persistence.LockModeType;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    Optional<Payment> findByBookingId(UUID bookingId);

    /** Bloquea el pago para cobrar o transferir sin carreras (doble clic, webhook a la vez). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.bookingId = :bookingId")
    Optional<Payment> findByBookingIdForUpdate(@Param("bookingId") UUID bookingId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.stripeCheckoutSession = :sessionId")
    Optional<Payment> findBySessionForUpdate(@Param("sessionId") String sessionId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.stripePaymentIntent = :paymentIntent")
    Optional<Payment> findByPaymentIntentForUpdate(@Param("paymentIntent") String paymentIntent);

    /** Reservas con la transferencia al transportista programada para {@code now} o antes. */
    @Query(value = "select booking_id from payments where status = 'held' and release_after <= :now"
            + " order by release_after", nativeQuery = true)
    List<UUID> findBookingsDueForRelease(@Param("now") OffsetDateTime now);
}
