package logistica.juncan.trips;

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import logistica.juncan.fleet.Vehicle;
import logistica.juncan.fleet.VehicleService;
import logistica.juncan.organizations.CurrentUserService;
import logistica.juncan.organizations.MemberRole;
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
import jakarta.persistence.LockModeType;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.linearref.LengthIndexedLine;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class TripService {

    /** Viaje con sus tramos ya calculados, listo para mapear a la respuesta. */
    public record TripDetails(Trip trip, List<TripLeg> legs) {
    }

    /** Lugar y ventana de una parada que se inserta en el viaje. */
    public record BookedPlace(Point location, String address, OffsetDateTime windowStart, OffsetDateTime windowEnd) {
    }

    /** Carga de una reserva: la recogida y la entrega se insertan como paradas del viaje. */
    public record BookingLoad(UUID bookingId, BookedPlace pickup, BookedPlace dropoff, int palletPositions,
            int weightKg, BigDecimal volumeM3) {
    }

    private final TripRepository trips;
    private final TripLegRepository legs;
    private final TripCapacityService capacity;
    private final OrganizationService organizations;
    private final VehicleService vehicles;
    private final EntityManager entityManager;
    private final CurrentUserService currentUser;
    private final ApplicationEventPublisher publisher;

    public TripService(TripRepository trips, TripLegRepository legs, TripCapacityService capacity,
            OrganizationService organizations, VehicleService vehicles, EntityManager entityManager,
            CurrentUserService currentUser, ApplicationEventPublisher publisher) {
        this.currentUser = currentUser;
        this.publisher = publisher;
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

    /**
     * Viajes publicados o en curso de todas las empresas, con sus tramos: solo para el operador
     * (backoffice, E5-1); la comprobación de operador la hace quien llama.
     */
    public List<TripDetails> findOpenForOperator() {
        return trips.findByStatusInOrderByDepartureAt(List.of(TripStatus.PUBLISHED, TripStatus.IN_PROGRESS))
                .stream().map(t -> new TripDetails(t, legs.findByTripIdOrderByIdx(t.getId()))).toList();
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
        if (trip.getDriverId() != null) {
            publishAssigned(trip);
        }
        return new TripDetails(trip, tripLegs);
    }

    @Transactional
    public TripDetails changeStatus(UUID orgId, UUID tripId, TripStatus target) {
        Trip trip = load(orgId, tripId);
        trip.changeStatus(target);
        return new TripDetails(trip, legs.findByTripIdOrderByIdx(tripId));
    }

    /**
     * Asigna el conductor del viaje (miembro de la empresa) o lo quita con {@code null}. Solo
     * mientras el viaje no haya terminado; al conductor nuevo le llega un aviso.
     */
    @Transactional
    public TripDetails assignDriver(UUID orgId, UUID tripId, UUID driverId) {
        Trip trip = load(orgId, tripId);
        if (trip.getStatus() == TripStatus.COMPLETED || trip.getStatus() == TripStatus.CANCELLED) {
            throw new BusinessRuleException("No se puede cambiar el conductor de un viaje %s"
                    .formatted(trip.getStatus() == TripStatus.COMPLETED ? "completado" : "cancelado"));
        }
        if (driverId != null) {
            requireMember(orgId, driverId);
        }
        boolean changed = driverId != null && !driverId.equals(trip.getDriverId());
        trip.assignDriver(driverId);
        if (changed) {
            publishAssigned(trip);
        }
        return new TripDetails(trip, legs.findByTripIdOrderByIdx(tripId));
    }

    private void publishAssigned(Trip trip) {
        List<TripStop> stops = trip.getStops();
        publisher.publishEvent(new TripDriverAssigned(trip.getId(), trip.getOrgId(), trip.getDriverId(),
                currentUser.currentUserId(), trip.getDepartureAt(),
                stops.isEmpty() ? null : stops.getFirst().getAddress(),
                stops.isEmpty() ? null : stops.getLast().getAddress()));
    }

    /** Viajes publicados o en curso asignados al usuario actual («Mi viaje»). */
    @Transactional
    public List<TripDetails> findForCurrentDriver() {
        UUID userId = currentUser.currentUserId();
        return trips.findByDriverIdAndStatusInOrderByDepartureAt(userId,
                        List.of(TripStatus.PUBLISHED, TripStatus.IN_PROGRESS)).stream()
                .map(t -> new TripDetails(withLoads(t), legs.findByTripIdOrderByIdx(t.getId())))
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

    /**
     * Recogida o entrega de una reserva registrada con su prueba (E11-3): el viaje tiene que estar
     * en curso y, si el conductor no había marcado la llegada a esa parada, se marca con la hora a
     * la que registró la prueba ({@code arrivedAt}; puede ser anterior si la registró sin conexión).
     */
    @Transactional
    public void markBookingStopReached(UUID tripId, UUID stopId, OffsetDateTime arrivedAt) {
        Trip trip = trips.findById(tripId).orElseThrow(() -> new NotFoundException("Viaje", tripId));
        if (trip.getStatus() != TripStatus.IN_PROGRESS) {
            throw new BusinessRuleException("Inicia el viaje antes de registrar la recogida o la entrega");
        }
        trip.getStops().stream().filter(s -> s.getId().equals(stopId)).findFirst()
                .filter(s -> s.getArrivedAt() == null)
                .ifPresent(s -> s.arrive(arrivedAt));
    }

    /**
     * Inserta en el viaje las paradas de recogida y entrega de una reserva y su carga (E9), y
     * regenera los tramos. Bloquea el viaje ({@code SELECT … FOR UPDATE}) para que dos reservas
     * simultáneas no vendan el mismo hueco: si algún tramo queda sin capacidad, lanza
     * {@link BusinessRuleException} y la transacción entera (aceptación incluida) se deshace.
     *
     * <p>Cada parada va en el tramo donde cae su proyección sobre la ruta, como en el matching
     * ({@code MatchRepository.findCandidates}); si recogida y entrega caen en el mismo tramo, se
     * reparten a un tercio y dos tercios de su {@code seq}. No se inserta en un tramo que el camión
     * ya ha recorrido.
     */
    @Transactional
    public TripDetails addBookingLoad(UUID tripId, BookingLoad load) {
        Trip trip = trips.findById(tripId).orElseThrow(() -> new NotFoundException("Viaje", tripId));
        // refresh con bloqueo: relee paradas y cargas aunque ya estuvieran en memoria
        entityManager.refresh(trip, LockModeType.PESSIMISTIC_WRITE);
        if (!trip.getStatus().isOpenForMatching()) {
            throw new BusinessRuleException("El viaje ya no admite mercancía");
        }
        if (trip.getRoute() == null) {
            throw new BusinessRuleException("El viaje no tiene ruta");
        }
        List<TripStop> stops = sortedStops(trip);
        LengthIndexedLine route = new LengthIndexedLine(trip.getRoute());
        double[] positions = stops.stream().mapToDouble(s -> route.project(s.getLocation().getCoordinate())).toArray();
        double pickupAt = route.project(load.pickup().location().getCoordinate());
        double dropoffAt = route.project(load.dropoff().location().getCoordinate());
        int lastLeg = stops.size() - 2;
        int fromLeg = Math.clamp(countUpTo(positions, pickupAt, true) - 1, 0, lastLeg);
        int toLeg = Math.clamp(countUpTo(positions, dropoffAt, false) - 1, fromLeg, lastLeg);
        if (stops.get(fromLeg + 1).getArrivedAt() != null) {
            throw new BusinessRuleException("El camión ya ha pasado por el punto de recogida");
        }

        BigDecimal pickupSeq;
        BigDecimal dropoffSeq;
        if (fromLeg == toLeg) {
            BigDecimal a = stops.get(fromLeg).getSeq();
            BigDecimal third = stops.get(fromLeg + 1).getSeq().subtract(a).divide(BigDecimal.valueOf(3), MathContext.DECIMAL64);
            pickupSeq = a.add(third);
            dropoffSeq = a.add(third).add(third);
        } else {
            pickupSeq = midpoint(stops.get(fromLeg), stops.get(fromLeg + 1));
            dropoffSeq = midpoint(stops.get(toLeg), stops.get(toLeg + 1));
        }
        TripStop pickup = trip.addStop(new TripStop(trip, pickupSeq, StopKind.PICKUP, load.pickup().location(),
                load.pickup().address(), load.pickup().windowStart(), load.pickup().windowEnd()));
        TripStop dropoff = trip.addStop(new TripStop(trip, dropoffSeq, StopKind.DROPOFF, load.dropoff().location(),
                load.dropoff().address(), load.dropoff().windowStart(), load.dropoff().windowEnd()));
        trip.addLoad(TripLoad.booking(trip, load.bookingId(), pickup, dropoff, load.palletPositions(),
                load.weightKg(), load.volumeM3()));

        // Ruta provisional otra vez en línea recta, ahora pasando por las paradas nuevas (E6-1).
        trip.setRoute(GeoPoint.line(sortedStops(trip).stream().map(TripStop::getLocation).toArray(Point[]::new)));
        // Las paradas nuevas necesitan id antes de calcular los tramos
        entityManager.flush();
        List<TripLeg> tripLegs = capacity.regenerate(trip, vehicles.getOwned(trip.getOrgId(), trip.getVehicleId()));
        trips.updateRouteLength(trip.getId());
        return new TripDetails(trip, tripLegs);
    }

    /**
     * Quita del viaje la carga de una reserva cancelada (E9-4) con sus paradas de recogida y
     * entrega, y regenera los tramos: la capacidad vuelve a estar libre. Bloquea el viaje como
     * {@link #addBookingLoad}. Si la reserva no tiene carga en el viaje, no hace nada.
     */
    @Transactional
    public void removeBookingLoad(UUID tripId, UUID bookingId) {
        Trip trip = trips.findById(tripId).orElseThrow(() -> new NotFoundException("Viaje", tripId));
        entityManager.refresh(trip, LockModeType.PESSIMISTIC_WRITE);
        TripLoad load = trip.getLoads().stream().filter(l -> bookingId.equals(l.getBookingId())).findFirst()
                .orElse(null);
        if (load == null) {
            return;
        }
        // Los tramos apuntan a las paradas: se borran antes que ellas (Hibernate ejecuta los
        // orphanRemoval antes que los demás borrados del flush).
        legs.deleteAll(legs.findByTripIdOrderByIdx(trip.getId()));
        legs.flush();
        trip.removeLoad(load);
        trip.setRoute(GeoPoint.line(sortedStops(trip).stream().map(TripStop::getLocation).toArray(Point[]::new)));
        entityManager.flush();
        capacity.regenerate(trip, vehicles.getOwned(trip.getOrgId(), trip.getVehicleId()));
        trips.updateRouteLength(trip.getId());
    }

    private static List<TripStop> sortedStops(Trip trip) {
        return trip.getStops().stream().sorted(Comparator.comparing(TripStop::getSeq)).toList();
    }

    /** Paradas cuya posición sobre la ruta es anterior (o igual, si {@code inclusive}) a {@code at}. */
    private static int countUpTo(double[] positions, double at, boolean inclusive) {
        double eps = 1e-9;
        int n = 0;
        for (double p : positions) {
            if (inclusive ? p <= at + eps : p < at - eps) n++;
        }
        return n;
    }

    private static BigDecimal midpoint(TripStop a, TripStop b) {
        return a.getSeq().add(b.getSeq()).divide(BigDecimal.valueOf(2), MathContext.DECIMAL64);
    }

    /** El conductor tiene que ser de la empresa y no un usuario cargador (rol {@code shipper_user}). */
    private void requireMember(UUID orgId, UUID userId) {
        boolean canDrive = organizations.members(orgId).stream()
                .anyMatch(m -> m.user().getId().equals(userId) && m.role() != MemberRole.SHIPPER_USER);
        if (!canDrive) {
            throw new BusinessRuleException("El conductor tiene que pertenecer a la empresa");
        }
    }

    private Trip load(UUID orgId, UUID tripId) {
        return withLoads(trips.findByIdAndOrgId(tripId, orgId).orElseThrow(() -> new NotFoundException("Viaje", tripId)));
    }

    /** Inicializa las cargas (perezosas) dentro de la transacción, para mapear la respuesta después. */
    private static Trip withLoads(Trip trip) {
        trip.getLoads().size();
        return trip;
    }
}
