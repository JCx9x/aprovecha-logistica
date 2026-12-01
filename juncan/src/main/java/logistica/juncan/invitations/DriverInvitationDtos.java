package logistica.juncan.invitations;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.OffsetDateTime;
import java.util.UUID;
import logistica.juncan.organizations.Organization;

public final class DriverInvitationDtos {
    private DriverInvitationDtos() {}
    public record CreateRequest(@Email String email, @Min(1) @Max(720) Integer expiresInHours) {}
    public record Response(UUID id, UUID orgId, String invitedEmail, OffsetDateTime expiresAt,
            DriverInvitationStatus status, String token, String inviteUrl) {
        static Response from(DriverInvitation i, String token, String inviteUrl) {
            return new Response(i.getId(), i.getOrgId(), i.getInvitedEmail(), i.getExpiresAt(), i.status(), token, inviteUrl);
        }
    }
    public record AcceptanceResponse(UUID orgId, String legalName, String role) {
        static AcceptanceResponse from(Organization o) { return new AcceptanceResponse(o.getId(), o.getLegalName(), "driver"); }
    }
}
