package logistica.juncan.bookings;

import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.UUID;
import logistica.juncan.bookings.BookingDtos.IncidentResponse;
import logistica.juncan.bookings.BookingDtos.OpenIncidentRequest;
import logistica.juncan.bookings.BookingDtos.OperatorIncidentResponse;
import logistica.juncan.bookings.BookingDtos.ResolveIncidentRequest;
import logistica.juncan.organizations.CurrentUserService;
import logistica.juncan.shared.BusinessRuleException;
import logistica.juncan.shared.NotFoundException;
import logistica.juncan.shipments.Shipment;
import logistica.juncan.shipments.ShipmentService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Incidencias de una reserva (E11-4). Cualquiera de las dos partes abre una mientras la reserva
 * sigue viva; mientras haya una abierta que {@code blocks_payout}, el módulo de pagos no
 * transfiere al transportista ({@link #hasBlockingIncident}). El operador la resuelve decidiendo
 * qué pasa con el pago ({@link IncidentOutcome}) y se publica {@link IncidentResolved}.
 *
 * <p>La incidencia no cambia el estado de la reserva: la operación sigue (un retraso no impide
 * entregar) y en el historial queda una anotación al abrirla y otra al resolverla.
 */
@Service
@Transactional(readOnly = true)
public class IncidentService {

    private final IncidentRepository incidents;
    private final BookingService bookings;
    private final BookingEventRepository events;
    private final ShipmentService shipments;
    private final CurrentUserService currentUser;
    private final ApplicationEventPublisher publisher;
    private final EntityManager entityManager;

    public IncidentService(IncidentRepository incidents, BookingService bookings, BookingEventRepository events,
            ShipmentService shipments, CurrentUserService currentUser, ApplicationEventPublisher publisher,
            EntityManager entityManager) {
        this.entityManager = entityManager;
        this.incidents = incidents;
        this.bookings = bookings;
        this.events = events;
        this.shipments = shipments;
        this.currentUser = currentUser;
        this.publisher = publisher;
    }

    @Transactional
    public IncidentResponse open(UUID orgId, UUID bookingId, OpenIncidentRequest request) {
        Booking booking = bookings.requireParty(orgId, bookingId);
        if (!booking.getStatus().isActive()) {
            throw new BusinessRuleException("La reserva está %s".formatted(
                    booking.getStatus() == BookingStatus.CANCELLED ? "cancelada" : "cerrada"));
        }
        UUID userId = currentUser.currentUserId();
        Incident incident = incidents.saveAndFlush(new Incident(bookingId, userId, orgId, request.kind(),
                request.description().strip()));
        events.save(new BookingEvent(bookingId, booking.getStatus(), booking.getStatus(), userId,
                "Incidencia abierta por el %s: %s".formatted(
                        booking.getCarrierOrgId().equals(orgId) ? "transportista" : "cargador",
                        request.kind().label())));
        // created_at lo rellena la base de datos
        entityManager.refresh(incident);
        publisher.publishEvent(new IncidentOpened(bookingId, incident.getId(), orgId, request.kind()));
        return toResponse(incident, booking);
    }

    /** Hay una incidencia abierta que retiene la transferencia al transportista. */
    public boolean hasBlockingIncident(UUID bookingId) {
        return incidents.existsBlocking(bookingId);
    }

    /** El operador resolvió alguna incidencia de la reserva con reembolso al cargador. */
    public boolean hasRefundDecision(UUID bookingId) {
        return incidents.existsRefundDecision(bookingId);
    }

    /** Incidencias para el operador: las abiertas (las más antiguas primero) o las últimas 200. */
    public List<OperatorIncidentResponse> findForOperator(boolean openOnly) {
        List<Incident> list = openOnly ? incidents.findOpen() : incidents.findRecent();
        return list.stream().map(this::toOperatorResponse).toList();
    }

    /**
     * El operador resuelve la incidencia. Si decide reembolsar y el dinero ya se transfirió, el
     * módulo de pagos lo rechaza al recibir {@link IncidentResolved} y no se guarda nada.
     */
    @Transactional
    public OperatorIncidentResponse resolve(UUID incidentId, ResolveIncidentRequest request) {
        Incident incident = incidents.findByIdForUpdate(incidentId)
                .orElseThrow(() -> new NotFoundException("Incidencia", incidentId));
        Booking booking = bookings.getInternal(incident.getBookingId());
        UUID operatorId = currentUser.currentUserId();
        incident.resolve(operatorId, request.outcome(), request.resolution().strip());
        events.save(new BookingEvent(booking.getId(), booking.getStatus(), booking.getStatus(), operatorId,
                "Incidencia resuelta por el operador: %s".formatted(request.outcome() == IncidentOutcome.REFUND
                        ? "se reembolsa el pago al cargador" : "sigue el cobro del transportista")));
        publisher.publishEvent(new IncidentResolved(booking.getId(), incident.getId(), request.outcome()));
        return toOperatorResponse(incident);
    }

    private OperatorIncidentResponse toOperatorResponse(Incident incident) {
        Booking b = bookings.getInternal(incident.getBookingId());
        Shipment shipment = shipments.findByIds(List.of(b.getShipmentId())).getFirst();
        return new OperatorIncidentResponse(toResponse(incident, b), b.getId(), b.getStatus(), b.getPriceCents(),
                bookings.party(b.getCarrierOrgId()), bookings.party(b.getShipperOrgId()),
                shipment.getPickupAddress() + " → " + shipment.getDropoffAddress());
    }

    static IncidentResponse toResponse(Incident i, Booking b) {
        return new IncidentResponse(i.getId(), i.getKind(), i.getDescription(),
                b.getCarrierOrgId().equals(i.getOpenedByOrgId()) ? "carrier" : "shipper", i.isBlocksPayout(),
                i.getCreatedAt(), i.getResolvedAt(), i.getOutcome(), i.getResolution());
    }
}
