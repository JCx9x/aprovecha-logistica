package logistica.juncan.payments;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;

/** Evento de webhook de Stripe ya procesado ({@code stripe_webhook_events}), para no repetirlo. */
@Entity
@Table(name = "stripe_webhook_events")
public class StripeWebhookEvent {

    @Id
    private String id;

    @Column(nullable = false)
    private String type;

    @Column(name = "received_at", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime receivedAt;

    protected StripeWebhookEvent() {
    }

    public String getId() { return id; }
    public String getType() { return type; }
    public OffsetDateTime getReceivedAt() { return receivedAt; }
}
