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

    /** Empresa del usuario con su rol en ella. */
    public record MembershipView(Organization organization, MemberRole role) {
    }

    /** Miembro de una empresa. */
    public record MemberView(User user, MemberRole role) {
    }

    private final OrganizationRepository repository;
    private final MembershipRepository memberships;
    private final UserRepository users;
    private final CurrentUserService currentUser;
    private final EntityManager entityManager;

    public OrganizationService(OrganizationRepository repository, MembershipRepository memberships,
            UserRepository users, CurrentUserService currentUser, EntityManager entityManager) {
        this.repository = repository;
        this.memberships = memberships;
        this.users = users;
        this.currentUser = currentUser;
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
        // Quien da de alta la empresa queda como propietario
        memberships.save(new Membership(currentUser.currentUserId(), org.getId(), MemberRole.OWNER));
        return org;
    }

    /** Empresas del usuario actual con su rol (GET /api/me). */
    @Transactional
    public List<MembershipView> membershipsOfCurrentUser() {
        UUID userId = currentUser.currentUserId();
        return memberships.findByUserId(userId).stream()
                .map(m -> new MembershipView(get(m.getOrgId()), m.getRole()))
                .sorted((a, b) -> a.organization().getLegalName().compareToIgnoreCase(b.organization().getLegalName()))
                .toList();
    }

    @Transactional
    public User currentUser() {
        return users.findById(currentUser.currentUserId()).orElseThrow();
    }

    public List<MemberView> members(UUID orgId) {
        get(orgId);
        return memberships.findByOrgId(orgId).stream()
                .map(m -> new MemberView(users.findById(m.getUserId()).orElseThrow(), m.getRole()))
                .sorted((a, b) -> a.user().getFullName().compareToIgnoreCase(b.user().getFullName()))
                .toList();
    }

    public boolean isMember(UUID orgId, UUID userId) {
        return memberships.existsByUserIdAndOrgId(userId, orgId);
    }
}
