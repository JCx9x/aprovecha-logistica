package logistica.juncan.organizations;

import jakarta.validation.Valid;
import logistica.juncan.organizations.OrganizationDtos.MeResponse;
import logistica.juncan.organizations.OrganizationDtos.UpdatePhoneRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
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

    /** Teléfono de contacto que verá la otra parte de una reserva en el chat (E10-1). */
    @PutMapping("/phone")
    public MeResponse updatePhone(@Valid @RequestBody UpdatePhoneRequest request) {
        return MeResponse.from(service.updateCurrentUserPhone(request.phone()), service.isOperator(),
                service.membershipsOfCurrentUser());
    }
}
