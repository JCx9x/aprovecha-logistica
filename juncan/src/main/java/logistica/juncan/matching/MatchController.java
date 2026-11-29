package logistica.juncan.matching;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import java.util.UUID;
import logistica.juncan.matching.MatchDtos.MatchResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/organizations/{orgId}")
public class MatchController {

    private final MatchingService service;

    public MatchController(MatchingService service) {
        this.service = service;
    }

    @GetMapping("/matches")
    public List<MatchResponse> list(@PathVariable UUID orgId, @RequestParam(required = false) MatchStatus status) {
        return service.findByOrganization(orgId, status).stream().map(MatchResponse::from).toList();
    }

    @GetMapping("/matches/{matchId}")
    public MatchResponse get(@PathVariable UUID orgId, @PathVariable UUID matchId) {
        return MatchResponse.from(service.get(orgId, matchId));
    }

    /** Busca viajes compatibles con la mercancía y devuelve todas sus coincidencias. */
    @PostMapping("/shipments/{shipmentId}/matches/search")
    public List<MatchResponse> search(@PathVariable UUID orgId, @PathVariable UUID shipmentId,
            @RequestParam(defaultValue = "" + MatchingService.DEFAULT_RADIUS_KM) @Min(1) @Max(100) int radiusKm) {
        return service.search(orgId, shipmentId, radiusKm).stream().map(MatchResponse::from).toList();
    }

    @GetMapping("/shipments/{shipmentId}/matches")
    public List<MatchResponse> byShipment(@PathVariable UUID orgId, @PathVariable UUID shipmentId) {
        return service.findByShipment(orgId, shipmentId).stream().map(MatchResponse::from).toList();
    }

    @GetMapping("/trips/{tripId}/matches")
    public List<MatchResponse> byTrip(@PathVariable UUID orgId, @PathVariable UUID tripId) {
        return service.findByTrip(orgId, tripId).stream().map(MatchResponse::from).toList();
    }
}
