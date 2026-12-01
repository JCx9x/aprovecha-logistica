package logistica.juncan.organizations;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public final class OrganizationDtos {

    private OrganizationDtos() {
    }

    public record CreateOrganizationRequest(
            @NotNull OrgKind kind,
            @NotBlank String legalName,
            @NotBlank String taxId,
            @Pattern(regexp = "[A-Z]{2}") String countryCode,
            String transportLicence) {
    }

    public record OrganizationResponse(
            UUID id,
            OrgKind kind,
            String legalName,
            String taxId,
            String countryCode,
            String transportLicence,
            VerificationStatus verification,
            OffsetDateTime createdAt) {

        static OrganizationResponse from(Organization o) {
            return new OrganizationResponse(o.getId(), o.getKind(), o.getLegalName(), o.getTaxId(),
                    o.getCountryCode(), o.getTransportLicence(), o.getVerification(), o.getCreatedAt());
        }
    }

    /** Usuario actual y sus empresas (GET /api/me). */
    public record MeResponse(UUID id, String email, String fullName, String phone, String locale, boolean operator,
            List<MembershipResponse> memberships) {

        static MeResponse from(User u, boolean operator, List<OrganizationService.MembershipView> memberships) {
            return new MeResponse(u.getId(), u.getEmail(), u.getFullName(), u.getPhone(), u.getLocale(),
                    operator, memberships.stream().map(MembershipResponse::from).toList());
        }
    }

    /** Teléfono de contacto: hasta 20 caracteres de dígitos, espacios, '+', '-' o paréntesis; vacío lo borra. */
    public record UpdatePhoneRequest(
            @Pattern(regexp = "^[0-9+()\\- ]{0,20}$",
                    message = "Teléfono no válido") String phone) {
    }

    public record MembershipResponse(UUID orgId, String legalName, OrgKind kind, VerificationStatus verification,
            MemberRole role) {

        static MembershipResponse from(OrganizationService.MembershipView m) {
            Organization o = m.organization();
            return new MembershipResponse(o.getId(), o.getLegalName(), o.getKind(), o.getVerification(), m.role());
        }
    }

    public record MemberResponse(UUID userId, String fullName, String email, MemberRole role) {

        static MemberResponse from(OrganizationService.MemberView m) {
            return new MemberResponse(m.user().getId(), m.user().getFullName(), m.user().getEmail(), m.role());
        }
    }
}
