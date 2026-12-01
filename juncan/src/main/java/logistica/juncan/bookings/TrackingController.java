package logistica.juncan.bookings;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import logistica.juncan.bookings.BookingDtos.DriverSessionResponse;
import logistica.juncan.bookings.BookingDtos.PingsRequest;
import logistica.juncan.bookings.BookingDtos.PingsResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Lado del conductor del seguimiento GPS (E11-1): sus sesiones activas y el envío de posiciones. */
@RestController
@RequestMapping("/api/organizations/{orgId}/tracking")
public class TrackingController {

    private final TrackingService service;

    public TrackingController(TrackingService service) {
        this.service = service;
    }

    @GetMapping("/sessions")
    public List<DriverSessionResponse> sessions(@PathVariable UUID orgId) {
        return service.activeSessionsOfCurrentUser(orgId);
    }

    @PostMapping("/pings")
    public PingsResult pings(@PathVariable UUID orgId, @Valid @RequestBody PingsRequest request) {
        return service.addPings(orgId, request.pings());
    }
}
