package logistica.juncan.bookings;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import logistica.juncan.shared.BusinessRuleException;

/**
 * Incidencia de una reserva (E11-4). Mientras está abierta y {@code blocks_payout}, la
 * transferencia al transportista queda retenida; la resuelve el operador con una decisión sobre
 * el pago ({@link IncidentOutcome}). Los adjuntos ({@code attachments}) todavía no se usan.
 */
@Entity
@Table(name = "incidents")
public class Incident {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "booking_id", nullable = false)
    private UUID bookingId;

    @Column(name = "opened_by", nullable = false)
    private UUID openedBy;

    @Column(name = "opened_by_org_id", nullable = false)
    private UUID openedByOrgId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private IncidentKind kind;

    @Column(nullable = false)
    private String description;

    @Column(name = "blocks_payout", nullable = false)
    private boolean blocksPayout = true;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "resolved_at")
    private OffsetDateTime resolvedAt;

    @Column(name = "resolved_by")
    private UUID resolvedBy;

    private String resolution;

    @Enumerated(EnumType.STRING)
    private IncidentOutcome outcome;

    protected Incident() {
    }

    Incident(UUID bookingId, UUID openedBy, UUID openedByOrgId, IncidentKind kind, String description) {
        this.bookingId = bookingId;
        this.openedBy = openedBy;
        this.openedByOrgId = openedByOrgId;
        this.kind = kind;
        this.description = description;
    }

    public boolean isOpen() {
        return resolvedAt == null;
    }

    void resolve(UUID operatorId, IncidentOutcome outcome, String resolution) {
        if (!isOpen()) {
            throw new BusinessRuleException("La incidencia ya está resuelta");
        }
        this.resolvedAt = OffsetDateTime.now(ZoneOffset.UTC);
        this.resolvedBy = operatorId;
        this.outcome = outcome;
        this.resolution = resolution;
    }

    public UUID getId() { return id; }
    public UUID getBookingId() { return bookingId; }
    public UUID getOpenedBy() { return openedBy; }
    public UUID getOpenedByOrgId() { return openedByOrgId; }
    public IncidentKind getKind() { return kind; }
    public String getDescription() { return description; }
    public boolean isBlocksPayout() { return blocksPayout; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getResolvedAt() { return resolvedAt; }
    public UUID getResolvedBy() { return resolvedBy; }
    public String getResolution() { return resolution; }
    public IncidentOutcome getOutcome() { return outcome; }
}
