package logistica.juncan.payments;

import java.util.UUID;

/** Se ha transferido al transportista su parte de un pago retenido (para los avisos, E10-2). */
public record PaymentReleased(UUID bookingId, UUID carrierOrgId, int carrierAmountCents) {
}
