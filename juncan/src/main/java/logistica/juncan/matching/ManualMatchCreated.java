package logistica.juncan.matching;

import java.util.UUID;

/** El operador ha propuesto una coincidencia manual (E5-2); los avisos (E10-2) la comunican a las dos partes. */
public record ManualMatchCreated(UUID matchId, UUID tripId, UUID shipmentId, UUID carrierOrgId, UUID shipperOrgId,
        String pickupAddress, String dropoffAddress) {
}
