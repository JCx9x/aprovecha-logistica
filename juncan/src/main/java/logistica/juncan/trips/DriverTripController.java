package logistica.juncan.trips;

import java.util.List;
import logistica.juncan.trips.TripDtos.TripResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** «Mi viaje»: viajes publicados o en curso asignados al usuario actual como conductor. */
@RestController
public class DriverTripController {

    private final TripService service;

    public DriverTripController(TripService service) {
        this.service = service;
    }

    @GetMapping("/api/me/trips")
    public List<TripResponse> myTrips() {
        return service.findForCurrentDriver().stream().map(TripResponse::from).toList();
    }
}
