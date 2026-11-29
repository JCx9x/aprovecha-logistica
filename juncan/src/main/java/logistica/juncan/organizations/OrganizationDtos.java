package logistica.juncan.organizations;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.time.OffsetDateTime;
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
}
