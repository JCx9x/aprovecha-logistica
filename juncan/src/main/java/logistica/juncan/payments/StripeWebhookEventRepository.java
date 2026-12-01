package logistica.juncan.payments;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StripeWebhookEventRepository extends JpaRepository<StripeWebhookEvent, String> {

    /** Registra el evento; devuelve 0 si ya estaba (Stripe lo ha reenviado). */
    @Modifying
    @Query(value = "insert into stripe_webhook_events (id, type) values (:id, :type) on conflict do nothing",
            nativeQuery = true)
    int register(@Param("id") String id, @Param("type") String type);
}
