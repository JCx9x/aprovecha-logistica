package logistica.juncan.shipments;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ShipmentRepository extends JpaRepository<Shipment, UUID> {

    List<Shipment> findByOrgIdOrderByCreatedAtDesc(UUID orgId);

    List<Shipment> findByOrgIdAndStatusOrderByCreatedAtDesc(UUID orgId, ShipmentStatus status);

    List<Shipment> findByIdIn(Collection<UUID> ids);

    /** Mercancías de todas las empresas en esos estados (backoffice, E5-1). */
    List<Shipment> findByStatusInOrderByCreatedAtDesc(Collection<ShipmentStatus> statuses);

    @EntityGraph(attributePaths = "items")
    Optional<Shipment> findByIdAndOrgId(UUID id, UUID orgId);
}
