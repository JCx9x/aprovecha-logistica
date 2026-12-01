package logistica.juncan.matching;

import java.util.UUID;

/**
 * Algo ha pasado en la negociación de una coincidencia (E8-2). Se publica dentro de la
 * transacción de la oferta; los avisos (E10-2) lo escuchan tras confirmarse.
 *
 * @param madeByOrgId empresa que hizo la oferta (en {@code ACCEPTED} y {@code REJECTED}, la que
 *                    la recibe de vuelta es esta: la otra parte es quien acepta o rechaza)
 * @param bookingId   reserva creada al aceptar; nula en el resto
 */
public record OfferEvent(Type type, UUID matchId, UUID offerId, UUID madeByOrgId, UUID carrierOrgId,
        UUID shipperOrgId, UUID tripId, UUID shipmentId, int amountCents, String pickupAddress,
        String dropoffAddress, UUID bookingId) {

    public enum Type {
        /** Oferta nueva sin otra pendiente. */
        MADE,
        /** Oferta que sustituye a una pendiente de la otra parte. */
        COUNTERED,
        ACCEPTED,
        REJECTED
    }

    /** Empresa de la otra parte respecto a quien hizo la oferta. */
    public UUID counterpartOf(UUID orgId) {
        return orgId.equals(carrierOrgId) ? shipperOrgId : carrierOrgId;
    }
}
