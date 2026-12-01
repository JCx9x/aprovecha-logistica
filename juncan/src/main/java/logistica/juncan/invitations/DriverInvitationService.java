package logistica.juncan.invitations;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import logistica.juncan.invitations.DriverInvitationDtos.AcceptanceResponse;
import logistica.juncan.invitations.DriverInvitationDtos.CreateRequest;
import logistica.juncan.invitations.DriverInvitationDtos.Response;
import logistica.juncan.organizations.MemberRole;
import logistica.juncan.organizations.Organization;
import logistica.juncan.organizations.OrganizationService;
import logistica.juncan.shared.BusinessRuleException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class DriverInvitationService {
    private final DriverInvitationRepository invitations;
    private final OrganizationService organizations;
    private final String deepLinkBase;
    private final SecureRandom random = new SecureRandom();

    public DriverInvitationService(DriverInvitationRepository invitations, OrganizationService organizations,
            @Value("${app.invitation.deep-link-base:juncan://invite/}") String deepLinkBase) {
        this.invitations = invitations; this.organizations = organizations; this.deepLinkBase = deepLinkBase.endsWith("/") ? deepLinkBase : deepLinkBase + "/";
    }

    @Transactional
    public Response create(UUID orgId, CreateRequest request) {
        Organization org = organizations.requireAdmin(orgId);
        if (org.getKind().value().equals("shipper")) throw new BusinessRuleException("Solo una empresa transportista puede invitar conductores");
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes(32));
        int hours = request.expiresInHours() == null ? 168 : request.expiresInHours();
        String email = request.email() == null || request.email().isBlank() ? null : request.email().trim().toLowerCase();
        DriverInvitation invitation = invitations.save(new DriverInvitation(orgId, email, hash(token), OffsetDateTime.now().plusHours(hours), organizations.currentUser().getId()));
        return Response.from(invitation, token, deepLinkBase + token);
    }

    public List<Response> list(UUID orgId) {
        organizations.requireAdmin(orgId);
        return invitations.findByOrgIdOrderByCreatedAtDesc(orgId).stream().map(i -> Response.from(i, null, null)).toList();
    }

    @Transactional
    public void revoke(UUID orgId, UUID id) {
        organizations.requireAdmin(orgId);
        DriverInvitation invitation = invitations.findByIdAndOrgId(id, orgId).orElseThrow(() -> new BusinessRuleException("La invitación no existe"));
        if (invitation.status() != DriverInvitationStatus.PENDING) throw new BusinessRuleException("Solo se puede revocar una invitación pendiente");
        invitation.revoke();
    }

    @Transactional
    public AcceptanceResponse accept(String rawToken) {
        DriverInvitation invitation = invitations.findByTokenHash(hash(rawToken)).orElseThrow(() -> new BusinessRuleException("La invitación no es válida"));
        if (invitation.status() != DriverInvitationStatus.PENDING) throw new BusinessRuleException("La invitación ya no está disponible");
        var user = organizations.currentUser();
        if (invitation.getInvitedEmail() != null && !invitation.getInvitedEmail().equalsIgnoreCase(user.getEmail())) throw new BusinessRuleException("La invitación está dirigida a otro email");
        Organization org = organizations.get(invitation.getOrgId());
        if (org.getKind().value().equals("shipper")) throw new BusinessRuleException("Solo una empresa transportista puede aceptar conductores");
        organizations.addDriverMember(org.getId(), user.getId());
        invitation.accept(user.getId());
        return AcceptanceResponse.from(org);
    }

    private byte[] randomBytes(int length) { byte[] bytes = new byte[length]; random.nextBytes(bytes); return bytes; }
    private static String hash(String value) { try { return Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); } }
}
