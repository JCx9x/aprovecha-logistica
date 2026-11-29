package logistica.juncan.trips;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import logistica.juncan.trips.TripDtos.AssignDriverRequest;
import logistica.juncan.trips.TripDtos.CreateTripRequest;
import logistica.juncan.trips.TripDtos.TripResponse;
import logistica.juncan.trips.TripDtos.TripSummaryResponse;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/organizations/{orgId}/trips")
public class TripController {

    private final TripService service;

    public TripController(TripService service) {
        this.service = service;
    }

    @GetMapping
    public List<TripSummaryResponse> list(@PathVariable UUID orgId,
            @RequestParam(required = false) TripStatus status) {
        return service.findByOrganization(orgId, status).stream().map(TripSummaryResponse::from).toList();
    }

    @GetMapping("/{tripId}")
    public TripResponse get(@PathVariable UUID orgId, @PathVariable UUID tripId) {
        return TripResponse.from(service.get(orgId, tripId));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TripResponse create(@PathVariable UUID orgId, @Valid @RequestBody CreateTripRequest request) {
        return TripResponse.from(service.create(orgId, request));
    }

    @PutMapping("/{tripId}/driver")
    public TripResponse assignDriver(@PathVariable UUID orgId, @PathVariable UUID tripId,
            @RequestBody AssignDriverRequest request) {
        return TripResponse.from(service.assignDriver(orgId, tripId, request.driverId()));
    }

    @PostMapping("/{tripId}/stops/{stopId}/arrive")
    public TripResponse arrive(@PathVariable UUID orgId, @PathVariable UUID tripId, @PathVariable UUID stopId) {
        return TripResponse.from(service.markStop(orgId, tripId, stopId, true));
    }

    @PostMapping("/{tripId}/stops/{stopId}/depart")
    public TripResponse depart(@PathVariable UUID orgId, @PathVariable UUID tripId, @PathVariable UUID stopId) {
        return TripResponse.from(service.markStop(orgId, tripId, stopId, false));
    }

    @PostMapping("/{tripId}/publish")
    public TripResponse publish(@PathVariable UUID orgId, @PathVariable UUID tripId) {
        return TripResponse.from(service.changeStatus(orgId, tripId, TripStatus.PUBLISHED));
    }

    @PostMapping("/{tripId}/start")
    public TripResponse start(@PathVariable UUID orgId, @PathVariable UUID tripId) {
        return TripResponse.from(service.changeStatus(orgId, tripId, TripStatus.IN_PROGRESS));
    }

    @PostMapping("/{tripId}/complete")
    public TripResponse complete(@PathVariable UUID orgId, @PathVariable UUID tripId) {
        return TripResponse.from(service.changeStatus(orgId, tripId, TripStatus.COMPLETED));
    }

    @PostMapping("/{tripId}/cancel")
    public TripResponse cancel(@PathVariable UUID orgId, @PathVariable UUID tripId) {
        return TripResponse.from(service.changeStatus(orgId, tripId, TripStatus.CANCELLED));
    }
}
