package logistica.juncan.invitations;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DriverInvitationRepository extends JpaRepository<DriverInvitation, UUID> {
    Optional<DriverInvitation> findByTokenHash(String tokenHash);
    List<DriverInvitation> findByOrgIdOrderByCreatedAtDesc(UUID orgId);
    Optional<DriverInvitation> findByIdAndOrgId(UUID id, UUID orgId);
}
