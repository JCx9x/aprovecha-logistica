package logistica.juncan.trips;

import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import logistica.juncan.fleet.Vehicle;
import logistica.juncan.shared.BusinessRuleException;
import logistica.juncan.shared.GeoPoint;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Regenera los tramos ({@code trip_legs}) de un viaje a partir de sus paradas y cargas. Se llama
 * en la misma transacción que cambia paradas o cargas (E6-2).
 *
 * <p>Una carga ocupa los tramos que van desde su parada de recogida hasta la anterior a su parada
 * de entrega: {@code libre_i = capacidad - Σ ocupación_c con idx(recogida_c) ≤ i < idx(entrega_c)}.
 * Si algún tramo queda en negativo se rechaza el cambio con {@link BusinessRuleException}.
 */
@Service
public class TripCapacityService {

    private final TripLegRepository legs;
    private final EntityManager entityManager;

    public TripCapacityService(TripLegRepository legs, EntityManager entityManager) {
        this.legs = legs;
        this.entityManager = entityManager;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public List<TripLeg> regenerate(Trip trip, Vehicle vehicle) {
        List<TripStop> stops = trip.getStops().stream()
                .sorted((a, b) -> a.getSeq().compareTo(b.getSeq()))
                .toList();
        int legCount = stops.size() - 1;
        int[] usedPositions = new int[legCount];
        int[] usedWeight = new int[legCount];
        BigDecimal[] usedVolume = new BigDecimal[legCount];
        Arrays.fill(usedVolume, BigDecimal.ZERO);

        for (TripLoad load : trip.getLoads()) {
            int from = stops.indexOf(load.getPickupStop());
            int to = stops.indexOf(load.getDropoffStop());
            if (from < 0 || to < 0 || from >= to) {
                throw new BusinessRuleException("La recogida de una carga tiene que ir antes que su entrega");
            }
            for (int i = from; i < to; i++) {
                usedPositions[i] += load.getPalletPositions();
                usedWeight[i] += load.getWeightKg();
                usedVolume[i] = usedVolume[i].add(load.getVolumeM3());
            }
        }

        List<TripLeg> result = new ArrayList<>(legCount);
        for (int i = 0; i < legCount; i++) {
            TripStop from = stops.get(i);
            TripStop to = stops.get(i + 1);
            int freePositions = vehicle.getPalletPositions() - usedPositions[i];
            int freeWeight = vehicle.getPayloadKg() - usedWeight[i];
            BigDecimal freeVolume = vehicle.getVolumeM3().subtract(usedVolume[i]);
            if (freePositions < 0 || freeWeight < 0 || freeVolume.signum() < 0) {
                throw new BusinessRuleException("Las cargas superan la capacidad del vehículo en el tramo %s → %s"
                        .formatted(from.getAddress(), to.getAddress()));
            }
            result.add(new TripLeg(trip.getId(), i, from.getId(), to.getId(),
                    GeoPoint.line(from.getLocation(), to.getLocation()), freePositions, freeWeight, freeVolume));
        }

        // Borrado por entidad (no masivo) para que el contexto de persistencia no guarde tramos viejos.
        legs.deleteAll(legs.findByTripIdOrderByIdx(trip.getId()));
        legs.flush();
        result.forEach(entityManager::persist);
        return result;
    }
}
