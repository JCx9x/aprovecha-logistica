package logistica.juncan.bookings;

import java.util.UUID;

/**
 * El operador ha resuelto una incidencia. Se publica dentro de la transacción: el módulo de
 * pagos lo escucha antes del commit para rechazar un reembolso imposible (el dinero ya se
 * transfirió) y después del commit para reembolsar o liberar el pago.
 */
public record IncidentResolved(UUID bookingId, UUID incidentId, IncidentOutcome outcome) {
}
