package logistica.juncan.bookings;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DeliveryProofRepository extends JpaRepository<DeliveryProof, UUID> {

    List<DeliveryProof> findByBookingIdOrderByCreatedAtAsc(UUID bookingId);

    Optional<DeliveryProof> findByIdAndBookingId(UUID id, UUID bookingId);

    Optional<DeliveryProof> findByBookingIdAndClientRequestId(UUID bookingId, UUID clientRequestId);
}
