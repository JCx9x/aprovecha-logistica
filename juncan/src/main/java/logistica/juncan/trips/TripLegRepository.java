package logistica.juncan.trips;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TripLegRepository extends JpaRepository<TripLeg, TripLeg.Key> {

    List<TripLeg> findByTripIdOrderByIdx(UUID tripId);

}
