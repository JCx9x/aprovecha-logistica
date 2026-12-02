package logistica.juncan.trips;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * La empresa ha asignado un conductor a un viaje (al publicarlo o después); los avisos (E10-2)
 * se lo comunican al conductor. No se publica al quitarlo ni al volver a asignar al mismo.
 */
public record TripDriverAssigned(UUID tripId, UUID orgId, UUID driverId, UUID assignedBy,
        OffsetDateTime departureAt, String originAddress, String destinationAddress) {
}
