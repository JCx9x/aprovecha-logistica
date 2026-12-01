package logistica.juncan.backoffice;

import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import logistica.juncan.backoffice.BackofficeDtos.ManualMatchRequest;
import logistica.juncan.backoffice.BackofficeDtos.OperatorShipmentResponse;
import logistica.juncan.backoffice.BackofficeDtos.OperatorTripResponse;
import logistica.juncan.backoffice.BackofficeDtos.PilotMetricsResponse;
import logistica.juncan.matching.MatchDtos.MatchResponse;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Backoffice del operador (E5-1, E5-2, E12-1). Sin ser operador, {@code 403}. */
@RestController
@RequestMapping("/api/operator")
public class BackofficeController {

    private final BackofficeService service;

    public BackofficeController(BackofficeService service) {
        this.service = service;
    }

    @GetMapping("/trips")
    public List<OperatorTripResponse> trips(@RequestParam(required = false) String corridor,
            @RequestParam(required = false) LocalDate from, @RequestParam(required = false) LocalDate to) {
        return service.trips(corridor, from, to);
    }

    @GetMapping("/shipments")
    public List<OperatorShipmentResponse> shipments(@RequestParam(required = false) String corridor,
            @RequestParam(required = false) LocalDate from, @RequestParam(required = false) LocalDate to) {
        return service.shipments(corridor, from, to);
    }

    @PostMapping("/matches")
    @ResponseStatus(HttpStatus.CREATED)
    public MatchResponse createMatch(@Valid @RequestBody ManualMatchRequest request) {
        return service.createManualMatch(request.tripId(), request.shipmentId());
    }

    @GetMapping("/metrics")
    public PilotMetricsResponse metrics(@RequestParam(required = false) String corridor,
            @RequestParam(required = false) LocalDate from, @RequestParam(required = false) LocalDate to) {
        return service.metrics(corridor, from, to);
    }
}
