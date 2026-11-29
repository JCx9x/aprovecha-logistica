package logistica.juncan.trips;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import logistica.juncan.fleet.Vehicle;
import logistica.juncan.fleet.VehicleService;
import logistica.juncan.organizations.CurrentUserService;
import logistica.juncan.organizations.OrgKind;
import logistica.juncan.organizations.Organization;
import logistica.juncan.organizations.OrganizationService;
import logistica.juncan.shared.BusinessRuleException;
import logistica.juncan.shared.GeoPoint;
import logistica.juncan.shared.NotFoundException;
import logistica.juncan.trips.TripDtos.CreateTripRequest;
import logistica.juncan.trips.TripDtos.OwnLoadRequest;
import logistica.juncan.trips.TripDtos.StopRequest;
import jakarta.persistence.EntityManager;
import org.locationtech.jts.geom.Point;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class TripService {

    /** Viaje con sus tramos ya calculados, listo para mapear a la respuesta. */
    public record TripDetails(Trip trip, List<TripLeg> legs) {
    }

    private final TripRepository trips;
    private final TripLegRepository legs;
    private final TripCapacityService capacity;
    private final OrganizationService organizations;
    private final VehicleService vehicles;
    private final EntityManager entityManager;
    private final CurrentUserService currentUser;

    public TripService(TripRepository trips, TripLegRepository legs, TripCapacityService capacity,
            OrganizationService organizations, VehicleService vehicles, EntityManager entityManager,
            CurrentUserService currentUser) {
        this.currentUser = currentUser;
        this.trips = trips;
        this.legs = legs;
        this.capacity = capacity;
        this.organizations = organizations;
        this.vehicles = vehicles;
        this.entityManager = entityManager;
    }

    public List<Trip> findByOrganization(UUID orgId, TripStatus status) {
        organizations.get(orgId);
        return status == null
                ? trips.findByOrgIdOrderByDepartureAtDesc(orgId)
                : trips.findByOrgIdAndStatusOrderByDepartureAtDesc(orgId, status);
    }

    /** Viajes con sus paradas, para mostrarlos desde otros módulos (p. ej. en una coincidencia). */
    public List<Trip> findByIds(Collection<UUID> ids) {
        return ids.isEmpty() ? List.of() : trips.findByIdIn(ids);
    }

    public TripDetails get(UUID orgId, UUID tripId) {
        Trip trip = load(orgId, tripId);
        return new TripDetails(trip, legs.findByTripIdOrderByIdx(tripId));
    }

    @Transactional
    public TripDetails create(UUID orgId, CreateTripRequest request) {
        Organization org = organizations.get(orgId);
        if (org.getKind() == OrgKind.SHIPPER) {
            throw new BusinessRuleException("Solo una empresa transportista puede publicar viajes");
        }
        Vehicle vehicle = vehicles.getOwned(orgId, request.vehicleId());
        if (!vehicle.isActive()) {
            throw new BusinessRuleException("El vehículo está dado de baja");
        }

        Trip trip = new Trip(orgId, vehicle.getId(), request.departureAt());
        if (request.driverId() != null) {
            requireMember(orgId, request.driverId());
            trip.assignDriver(request.driverId());
        }
        trip.setPlanning(request.departureFlexMin(), request.maxDetourKm(), request.maxDetourMin(),
                request.priceFloorCents());

        List<StopRequest> stopRequests = request.stops();
        List<TripStop> stops = new ArrayList<>(stopRequests.size());
        for (int i = 0; i < stopRequests.size(); i++) {
            StopRequest s = stopRequests.get(i);
            if (s.windowStart() != null && s.windowEnd() != null && s.windowEnd().isBefore(s.windowStart())) {
                throw new BusinessRuleException("La ventana horaria de la parada %d termina antes de empezar"
                        .formatted(i + 1));
            }
            StopKind kind = i == 0 ? StopKind.ORIGIN
                    : i == stopRequests.size() - 1 ? StopKind.DESTINATION : StopKind.OWN_STOP;
            stops.add(trip.addStop(new TripStop(trip, BigDecimal.valueOf(i + 1), kind, s.location().toPoint(),
                    s.address().trim(), s.windowStart(), s.windowEnd())));
        }

        if (request.ownLoads() != null) {
            for (OwnLoadRequest l : request.ownLoads()) {
                if (l.dropoffStopIndex() >= stops.size() || l.pickupStopIndex() >= l.dropoffStopIndex()) {
                    throw new BusinessRuleException(
                            "Cada carga propia necesita una parada de recogida anterior a la de entrega");
                }
                trip.addLoad(TripLoad.own(trip, stops.get(l.pickupStopIndex()), stops.get(l.dropoffStopIndex()),
                        l.palletPositions(), l.weightKg(), l.volumeM3()));
            }
        }

        // Ruta provisional: línea recta entre paradas hasta integrar Amazon Location (E6-1).
        trip.setRoute(GeoPoint.line(stops.stream().map(TripStop::getLocation).toArray(Point[]::new)));

        trips.save(trip);
        List<TripLeg> tripLegs = capacity.regenerate(trip, vehicle);
        trips.updateRouteLength(trip.getId());
        entityManager.refresh(trip);
        return new TripDetails(trip, tripLegs);
    }

    @Transactional
    public TripDetails changeStatus(UUID orgId, UUID tripId, TripStatus target) {
        Trip trip = load(orgId, tripId);
        trip.changeStatus(target);
        return new TripDetails(trip, legs.findByTripIdOrderByIdx(tripId));
    }

    @Transactional
    public TripDetails assignDriver(UUID orgId, UUID tripId, UUID driverId) {
        Trip trip = load(orgId, tripId);
        if (driverId != null) {
            requireMember(orgId, driverId);
        }
        trip.assignDriver(driverId);
        return new TripDetails(trip, legs.findByTripIdOrderByIdx(tripId));
    }

    /** Viajes publicados o en curso asignados al usuario actual («Mi viaje»). */
    @Transactional
    public List<TripDetails> findForCurrentDriver() {
        UUID userId = currentUser.currentUserId();
        return trips.findByDriverIdAndStatusInOrderByDepartureAt(userId,
                        List.of(TripStatus.PUBLISHED, TripStatus.IN_PROGRESS)).stream()
                .map(t -> new TripDetails(t, legs.findByTripIdOrderByIdx(t.getId())))
                .toList();
    }

    /** Llegada ({@code arrive}) o salida a una parada; el viaje tiene que estar en curso. */
    @Transactional
    public TripDetails markStop(UUID orgId, UUID tripId, UUID stopId, boolean arrival) {
        Trip trip = load(orgId, tripId);
        if (trip.getStatus() != TripStatus.IN_PROGRESS) {
            throw new BusinessRuleException("Inicia el viaje antes de marcar paradas");
        }
        TripStop stop = trip.getStops().stream().filter(s -> s.getId().equals(stopId)).findFirst()
                .orElseThrow(() -> new NotFoundException("Parada", stopId));
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        if (arrival) {
            stop.arrive(now);
        } else {
            stop.depart(now);
        }
        return new TripDetails(trip, legs.findByTripIdOrderByIdx(tripId));
    }

    private void requireMember(UUID orgId, UUID userId) {
        if (!organizations.isMember(orgId, userId)) {
            throw new BusinessRuleException("El conductor tiene que pertenecer a la empresa");
        }
    }

    private Trip load(UUID orgId, UUID tripId) {
        return trips.findByIdAndOrgId(tripId, orgId).orElseThrow(() -> new NotFoundException("Viaje", tripId));
    }
}
