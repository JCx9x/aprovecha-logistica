package logistica.juncan.shipments;

import jakarta.persistence.EntityManager;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import logistica.juncan.organizations.CurrentUserService;
import logistica.juncan.organizations.OrgKind;
import logistica.juncan.organizations.OrganizationService;
import logistica.juncan.shared.BusinessRuleException;
import logistica.juncan.shared.NotFoundException;
import logistica.juncan.shipments.ShipmentDtos.CreateShipmentRequest;
import logistica.juncan.shipments.ShipmentDtos.ItemRequest;
import logistica.juncan.shipments.ShipmentDtos.PlaceRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ShipmentService {

    private final ShipmentRepository shipments;
    private final OrganizationService organizations;
    private final CurrentUserService currentUser;
    private final EntityManager entityManager;

    public ShipmentService(ShipmentRepository shipments, OrganizationService organizations,
            CurrentUserService currentUser, EntityManager entityManager) {
        this.shipments = shipments;
        this.organizations = organizations;
        this.currentUser = currentUser;
        this.entityManager = entityManager;
    }

    public List<Shipment> findByOrganization(UUID orgId, ShipmentStatus status) {
        organizations.get(orgId);
        return status == null
                ? shipments.findByOrgIdOrderByCreatedAtDesc(orgId)
                : shipments.findByOrgIdAndStatusOrderByCreatedAtDesc(orgId, status);
    }

    public Shipment get(UUID orgId, UUID shipmentId) {
        return shipments.findByIdAndOrgId(shipmentId, orgId)
                .orElseThrow(() -> new NotFoundException("Mercancía", shipmentId));
    }

    /** Mercancías por id, para mostrarlas desde otros módulos (p. ej. en una coincidencia). */
    public List<Shipment> findByIds(Collection<UUID> ids) {
        return ids.isEmpty() ? List.of() : shipments.findByIdIn(ids);
    }

    /**
     * Mercancías publicadas sin reservar de todas las empresas: solo para el operador (backoffice,
     * E5-1); la comprobación de operador la hace quien llama.
     */
    public List<Shipment> findOpenForOperator() {
        return shipments.findByStatusInOrderByCreatedAtDesc(List.of(ShipmentStatus.OPEN, ShipmentStatus.MATCHED));
    }

    /** El matching encontró al menos una coincidencia: {@code open → matched}. */
    @Transactional
    public void markMatched(UUID shipmentId) {
        Shipment shipment = shipments.findById(shipmentId)
                .orElseThrow(() -> new NotFoundException("Mercancía", shipmentId));
        if (shipment.getStatus() == ShipmentStatus.OPEN) {
            shipment.changeStatus(ShipmentStatus.MATCHED);
        }
    }

    /**
     * Se aceptó una oferta y nace la reserva: {@code open/matched → booked}. Devuelve la mercancía
     * para que la reserva copie recogida, entrega y totales.
     */
    @Transactional
    public Shipment markBooked(UUID shipmentId) {
        Shipment shipment = shipments.findById(shipmentId)
                .orElseThrow(() -> new NotFoundException("Mercancía", shipmentId));
        shipment.changeStatus(ShipmentStatus.BOOKED);
        return shipment;
    }

    /** Se canceló su reserva (E9-4): {@code booked → open}, para que pueda casar con otro viaje. */
    @Transactional
    public void markBookingCancelled(UUID shipmentId) {
        Shipment shipment = shipments.findById(shipmentId)
                .orElseThrow(() -> new NotFoundException("Mercancía", shipmentId));
        shipment.changeStatus(ShipmentStatus.OPEN);
    }

    /** El conductor registró la entrega de la reserva (E11-3): {@code booked → delivered}. */
    @Transactional
    public void markDelivered(UUID shipmentId) {
        Shipment shipment = shipments.findById(shipmentId)
                .orElseThrow(() -> new NotFoundException("Mercancía", shipmentId));
        shipment.changeStatus(ShipmentStatus.DELIVERED);
    }

    @Transactional
    public Shipment create(UUID orgId, CreateShipmentRequest request) {
        if (organizations.get(orgId).getKind() == OrgKind.CARRIER) {
            throw new BusinessRuleException("Solo una empresa cargadora puede publicar mercancía");
        }
        PlaceRequest pickup = request.pickup();
        PlaceRequest dropoff = request.dropoff();
        requireWindow(pickup, "recogida");
        requireWindow(dropoff, "entrega");
        if (!dropoff.to().isAfter(pickup.from())) {
            throw new BusinessRuleException("La ventana de entrega tiene que terminar después de que empiece la recogida");
        }

        Shipment shipment = new Shipment(orgId, currentUser.currentUserId(), pickup.location().toPoint(),
                pickup.address().trim(), pickup.from(), pickup.to(), dropoff.location().toPoint(),
                dropoff.address().trim(), dropoff.from(), dropoff.to(), request.targetPriceCents(),
                request.notes());
        for (ItemRequest i : request.items()) {
            PalletType pallet = i.pallet() == null ? PalletType.EURO : i.pallet();
            int length = i.lengthMm() != null ? i.lengthMm() : defaultLength(pallet);
            int width = i.widthMm() != null ? i.widthMm() : defaultWidth(pallet);
            shipment.addItem(new ShipmentItem(shipment, pallet, i.quantity(), length, width, i.heightMm(),
                    i.weightKg(), Boolean.TRUE.equals(i.stackable()), Boolean.TRUE.equals(i.fragile())));
        }
        ShipmentTotals totals = ShipmentTotals.of(shipment.getItems());
        shipment.setTotals(totals.positions(), totals.weightKg(), totals.volumeM3());

        shipments.saveAndFlush(shipment);
        // created_at y las ventanas (lower/upper del rango) los devuelve la base de datos
        entityManager.refresh(shipment);
        return shipment;
    }

    @Transactional
    public Shipment changeStatus(UUID orgId, UUID shipmentId, ShipmentStatus target) {
        Shipment shipment = get(orgId, shipmentId);
        // Desde booked solo se sale por la operación (entrega) o cancelando la reserva
        if (shipment.getStatus() == ShipmentStatus.BOOKED) {
            throw new BusinessRuleException("La mercancía está reservada: para liberarla, cancela la reserva");
        }
        shipment.changeStatus(target);
        return shipment;
    }

    private static void requireWindow(PlaceRequest place, String name) {
        if (!place.to().isAfter(place.from())) {
            throw new BusinessRuleException("La ventana de %s tiene que terminar después de empezar".formatted(name));
        }
    }

    /** Medidas por defecto si la línea no las indica: europalé 1.200 × 800, americano 1.200 × 1.000. */
    private static int defaultLength(PalletType pallet) {
        if (pallet == PalletType.OTHER) {
            throw new BusinessRuleException("Indica largo y ancho de los bultos que no son europalé ni palé americano");
        }
        return 1200;
    }

    private static int defaultWidth(PalletType pallet) {
        return pallet == PalletType.AMERICAN ? 1000 : 800;
    }
}
