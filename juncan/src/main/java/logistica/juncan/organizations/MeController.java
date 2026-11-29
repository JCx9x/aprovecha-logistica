package logistica.juncan.organizations;

import logistica.juncan.organizations.OrganizationDtos.MeResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Usuario de la petición. Los viajes asignados al conductor están en {@code GET /api/me/trips}. */
@RestController
@RequestMapping("/api/me")
public class MeController {

    private final OrganizationService service;

    public MeController(OrganizationService service) {
        this.service = service;
    }

    @GetMapping
    public MeResponse me() {
        return MeResponse.from(service.currentUser(), service.isOperator(), service.membershipsOfCurrentUser());
    }
}
