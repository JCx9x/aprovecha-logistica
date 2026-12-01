package logistica.juncan.payments;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StripeAccountRepository extends JpaRepository<StripeAccount, UUID> {

    Optional<StripeAccount> findByStripeAccountId(String stripeAccountId);
}
