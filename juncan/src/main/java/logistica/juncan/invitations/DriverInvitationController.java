package logistica.juncan.invitations;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import logistica.juncan.invitations.DriverInvitationDtos.AcceptanceResponse;
import logistica.juncan.invitations.DriverInvitationDtos.CreateRequest;
import logistica.juncan.invitations.DriverInvitationDtos.Response;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
public class DriverInvitationController {
    private final DriverInvitationService service;
    public DriverInvitationController(DriverInvitationService service) { this.service = service; }
    @PostMapping("/api/organizations/{orgId}/driver-invitations")
    @ResponseStatus(HttpStatus.CREATED)
    public Response create(@PathVariable UUID orgId, @Valid @RequestBody CreateRequest request) { return service.create(orgId, request); }
    @GetMapping("/api/organizations/{orgId}/driver-invitations")
    public List<Response> list(@PathVariable UUID orgId) { return service.list(orgId); }
    @PostMapping("/api/organizations/{orgId}/driver-invitations/{id}/revoke")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revoke(@PathVariable UUID orgId, @PathVariable UUID id) { service.revoke(orgId, id); }
    @PostMapping("/api/invitations/{token}/accept")
    public AcceptanceResponse accept(@PathVariable String token) { return service.accept(token); }
}
