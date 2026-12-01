package logistica.juncan.bookings;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import logistica.juncan.bookings.BookingDtos.OperatorIncidentResponse;
import logistica.juncan.bookings.BookingDtos.ResolveIncidentRequest;
import logistica.juncan.organizations.OrganizationService;
import logistica.juncan.shared.ForbiddenException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Incidencias para el operador (E11-4): listado y resolución con decisión sobre el pago. */
@RestController
@RequestMapping("/api/operator/incidents")
public class OperatorIncidentController {

    private final IncidentService incidents;
    private final OrganizationService organizations;

    public OperatorIncidentController(IncidentService incidents, OrganizationService organizations) {
        this.incidents = incidents;
        this.organizations = organizations;
    }

    /** {@code open=true} (por defecto): solo las abiertas; {@code false}: las últimas 200. */
    @GetMapping
    public List<OperatorIncidentResponse> list(@RequestParam(defaultValue = "true") boolean open) {
        requireOperator();
        return incidents.findForOperator(open);
    }

    @PostMapping("/{incidentId}/resolve")
    public OperatorIncidentResponse resolve(@PathVariable UUID incidentId,
            @Valid @RequestBody ResolveIncidentRequest request) {
        requireOperator();
        return incidents.resolve(incidentId, request);
    }

    private void requireOperator() {
        if (!organizations.isOperator()) {
            throw new ForbiddenException("Solo el operador gestiona las incidencias");
        }
    }
}
