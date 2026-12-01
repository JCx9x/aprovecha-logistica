package logistica.juncan.organizations;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MembershipRepository extends JpaRepository<Membership, Membership.Key> {

    List<Membership> findByUserId(UUID userId);

    List<Membership> findByOrgId(UUID orgId);

    boolean existsByUserIdAndOrgId(UUID userId, UUID orgId);

    java.util.Optional<Membership> findByUserIdAndOrgId(UUID userId, UUID orgId);
}
