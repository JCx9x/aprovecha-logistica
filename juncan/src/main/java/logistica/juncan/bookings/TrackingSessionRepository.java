package logistica.juncan.bookings;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TrackingSessionRepository extends JpaRepository<TrackingSession, UUID> {

    List<TrackingSession> findByBookingIdAndEndedAtIsNull(UUID bookingId);

    List<TrackingSession> findByDriverIdAndEndedAtIsNull(UUID driverId);

    Optional<TrackingSession> findFirstByBookingIdOrderByStartedAtDesc(UUID bookingId);
}
