package logistica.juncan.organizations;

import logistica.juncan.organizations.OrganizationDtos.CreateOrganizationRequest;
import logistica.juncan.shared.NotFoundException;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class OrganizationService {

    private final OrganizationRepository repository;
    private final EntityManager entityManager;

    public OrganizationService(OrganizationRepository repository, EntityManager entityManager) {
        this.repository = repository;
        this.entityManager = entityManager;
    }

    public List<Organization> findAll() {
        return repository.findAll();
    }

    public Organization get(UUID id) {
        return repository.findById(id).orElseThrow(() -> new NotFoundException("Empresa", id));
    }

    public boolean exists(UUID id) {
        return repository.existsById(id);
    }

    @Transactional
    public Organization create(CreateOrganizationRequest request) {
        Organization org = repository.saveAndFlush(new Organization(request.kind(), request.legalName(),
                request.taxId(), request.countryCode(), request.transportLicence()));
        // created_at lo rellena la base de datos
        entityManager.refresh(org);
        return org;
    }
}
