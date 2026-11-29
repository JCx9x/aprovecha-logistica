package logistica.juncan.fleet;

import logistica.juncan.fleet.VehicleDtos.CreateVehicleRequest;
import logistica.juncan.organizations.OrganizationService;
import logistica.juncan.shared.NotFoundException;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class VehicleService {

    private final VehicleRepository repository;
    private final OrganizationService organizations;

    public VehicleService(VehicleRepository repository, OrganizationService organizations) {
        this.repository = repository;
        this.organizations = organizations;
    }

    public List<Vehicle> findByOrganization(UUID orgId) {
        requireOrganization(orgId);
        return repository.findByOrgIdOrderByPlate(orgId);
    }

    /** Vehículo de la empresa; 404 si no existe o es de otra empresa. */
    public Vehicle getOwned(UUID orgId, UUID vehicleId) {
        return repository.findById(vehicleId)
                .filter(v -> v.getOrgId().equals(orgId))
                .orElseThrow(() -> new NotFoundException("Vehículo", vehicleId));
    }

    @Transactional
    public Vehicle create(UUID orgId, CreateVehicleRequest request) {
        requireOrganization(orgId);
        Vehicle vehicle = new Vehicle(orgId, request.plate().trim().toUpperCase(), request.payloadKg(),
                request.volumeM3());
        vehicle.setInnerDimensions(request.innerLengthMm(), request.innerWidthMm(), request.innerHeightMm());
        vehicle.setPalletPositions(request.palletPositions());
        return repository.saveAndFlush(vehicle);
    }

    private void requireOrganization(UUID orgId) {
        if (!organizations.exists(orgId)) {
            throw new NotFoundException("Empresa", orgId);
        }
    }
}
