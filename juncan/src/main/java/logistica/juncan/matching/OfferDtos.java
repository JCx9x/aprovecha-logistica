package logistica.juncan.matching;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.UUID;

public final class OfferDtos {

    private OfferDtos() {
    }

    /** Oferta o contraoferta. Caduca a las {@code expiresInHours} (48 por defecto, máximo una semana). */
    public record CreateOfferRequest(
            @NotNull @Positive Integer amountCents,
            @Size(max = 2000) String conditions,
            @Min(1) @Max(168) Integer expiresInHours) {
    }

    /** {@code madeByMe}: la oferta es de la empresa de la ruta ({@code orgId}). */
    public record OfferResponse(
            UUID id,
            UUID matchId,
            UUID madeByOrgId,
            UUID madeByUserId,
            boolean madeByMe,
            int amountCents,
            String conditions,
            OfferStatus status,
            OffsetDateTime expiresAt,
            OffsetDateTime createdAt) {

        static OfferResponse from(Offer o, UUID viewerOrgId) {
            return new OfferResponse(o.getId(), o.getMatchId(), o.getMadeByOrg(), o.getMadeByUser(),
                    o.getMadeByOrg().equals(viewerOrgId), o.getAmountCents(), o.getConditions(), o.getStatus(),
                    o.getExpiresAt(), o.getCreatedAt());
        }
    }
}
