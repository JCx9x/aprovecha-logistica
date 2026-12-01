package logistica.juncan.bookings;

import java.util.UUID;

/** Una de las partes ha abierto una incidencia (E11-4); los avisos (E10-2) se lo dicen a la otra. */
public record IncidentOpened(UUID bookingId, UUID incidentId, UUID openedByOrgId, IncidentKind kind) {
}
