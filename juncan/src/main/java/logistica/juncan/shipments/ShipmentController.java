package logistica.juncan.shipments;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import logistica.juncan.shipments.ShipmentDtos.CreateShipmentRequest;
import logistica.juncan.shipments.ShipmentDtos.ShipmentResponse;
import logistica.juncan.shipments.ShipmentDtos.ShipmentSummaryResponse;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/organizations/{orgId}/shipments")
public class ShipmentController {

    private final ShipmentService service;

    public ShipmentController(ShipmentService service) {
        this.service = service;
    }

    @GetMapping
    public List<ShipmentSummaryResponse> list(@PathVariable UUID orgId,
            @RequestParam(required = false) ShipmentStatus status) {
        return service.findByOrganization(orgId, status).stream().map(ShipmentSummaryResponse::from).toList();
    }

    @GetMapping("/{shipmentId}")
    public ShipmentResponse get(@PathVariable UUID orgId, @PathVariable UUID shipmentId) {
        return ShipmentResponse.from(service.get(orgId, shipmentId));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ShipmentResponse create(@PathVariable UUID orgId, @Valid @RequestBody CreateShipmentRequest request) {
        return ShipmentResponse.from(service.create(orgId, request));
    }

    @PostMapping("/{shipmentId}/publish")
    public ShipmentResponse publish(@PathVariable UUID orgId, @PathVariable UUID shipmentId) {
        return ShipmentResponse.from(service.changeStatus(orgId, shipmentId, ShipmentStatus.OPEN));
    }

    @PostMapping("/{shipmentId}/cancel")
    public ShipmentResponse cancel(@PathVariable UUID orgId, @PathVariable UUID shipmentId) {
        return ShipmentResponse.from(service.changeStatus(orgId, shipmentId, ShipmentStatus.CANCELLED));
    }
}
