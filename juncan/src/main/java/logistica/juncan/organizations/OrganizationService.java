package logistica.juncan.organizations;

import logistica.juncan.organizations.OrganizationDtos.CreateOrganizationRequest;
import logistica.juncan.shared.NotFoundException;
import logistica.juncan.shared.ForbiddenException;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Optional;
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
    private final OrganizationAccess access;

    public OrganizationService(OrganizationRepository repository, MembershipRepository memberships,
            UserRepository users, CurrentUserService currentUser, EntityManager entityManager,
            OrganizationAccess access) {
        this.access = access;
        this.repository = repository;
        this.memberships = memberships;
        this.users = users;
        this.currentUser = currentUser;
        this.entityManager = entityManager;
    }

    /** Todas para el operador o en local; si no, solo las empresas del usuario. */
    @Transactional
    public List<Organization> findAll() {
        if (!access.restricted()) {
            return repository.findAll();
        }
        return repository.findAllById(memberships.findByUserId(currentUser.currentUserId()).stream()
                .map(Membership::getOrgId).toList());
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

    /** Cambia el teléfono de contacto del usuario actual (vacío lo borra). */
    @Transactional
    public User updateCurrentUserPhone(String phone) {
        User user = users.findById(currentUser.currentUserId()).orElseThrow();
        user.changePhone(phone == null || phone.isBlank() ? null : phone.trim());
        return user;
    }

    /** El usuario actual es miembro de alguna de las empresas (o no se comprueban permisos). */
    @Transactional
    public boolean currentUserBelongsToAny(UUID... orgIds) {
        if (!access.restricted()) return true;
        UUID userId = currentUser.currentUserId();
        for (UUID orgId : orgIds) {
            if (memberships.existsByUserIdAndOrgId(userId, orgId)) return true;
        }
        return false;
    }

    /** Usuario por id, para mostrar su nombre desde otros módulos (p. ej. el conductor de una reserva). */
    public Optional<User> findUser(UUID userId) {
        return users.findById(userId);
    }

    public boolean isMember(UUID orgId, UUID userId) {
        return memberships.existsByUserIdAndOrgId(userId, orgId);
    }

    public boolean isOperator() {
        return currentUser.isOperator();
    }

    /** Comprueba que el usuario actual puede gestionar miembros e invitaciones. */
    public Organization requireAdmin(UUID orgId) {
        Organization organization = get(orgId);
        if (!access.restricted()) return organization;
        MemberRole role = memberships.findByUserIdAndOrgId(currentUser.currentUserId(), orgId)
                .map(Membership::getRole).orElseThrow(() -> new ForbiddenException("No perteneces a esta empresa"));
        if (role != MemberRole.OWNER && role != MemberRole.DISPATCHER) {
            throw new ForbiddenException("Solo el propietario o un gestor puede administrar conductores");
        }
        return organization;
    }

    @Transactional
    public void addDriverMember(UUID orgId, UUID userId) {
        if (memberships.existsByUserIdAndOrgId(userId, orgId)) {
            throw new logistica.juncan.shared.BusinessRuleException("El usuario ya pertenece a esta empresa");
        }
        memberships.save(new Membership(userId, orgId, MemberRole.DRIVER));
    }
}
