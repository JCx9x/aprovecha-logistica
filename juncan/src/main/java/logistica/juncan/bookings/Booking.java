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
import java.util.UUID;
import logistica.juncan.shared.BusinessRuleException;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Reserva: el acuerdo que nace al aceptar una oferta (E9). Une la coincidencia, la oferta, el
 * viaje y la mercancía (1 mercancía = 1 reserva en el MVP) con el precio pactado y la comisión.
 * La carga que ocupa en el viaje es el {@code trip_loads} con su {@code booking_id}.
 */
@Entity
@Table(name = "bookings")
public class Booking {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "match_id", nullable = false, unique = true)
    private UUID matchId;

    @Column(name = "offer_id", nullable = false, unique = true)
    private UUID offerId;

    @Column(name = "trip_id", nullable = false)
    private UUID tripId;

    @Column(name = "shipment_id", nullable = false, unique = true)
    private UUID shipmentId;

    @Column(name = "carrier_org_id", nullable = false)
    private UUID carrierOrgId;

    @Column(name = "shipper_org_id", nullable = false)
    private UUID shipperOrgId;

    @Column(name = "price_cents", nullable = false)
    private int priceCents;

    @Column(name = "platform_fee_cents", nullable = false)
    private int platformFeeCents;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "booking_status")
    private BookingStatus status = BookingStatus.CONFIRMED;

    @Column(name = "terms_version", nullable = false)
    private String termsVersion;

    @Column(name = "confirmed_at", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime confirmedAt;

    protected Booking() {
    }

    Booking(UUID matchId, UUID offerId, UUID tripId, UUID shipmentId, UUID carrierOrgId, UUID shipperOrgId,
            int priceCents, int platformFeeCents, String termsVersion) {
        this.matchId = matchId;
        this.offerId = offerId;
        this.tripId = tripId;
        this.shipmentId = shipmentId;
        this.carrierOrgId = carrierOrgId;
        this.shipperOrgId = shipperOrgId;
        this.priceCents = priceCents;
        this.platformFeeCents = platformFeeCents;
        this.termsVersion = termsVersion;
    }

    /** La empresa es una de las dos partes de la reserva. */
    boolean involves(UUID orgId) {
        return carrierOrgId.equals(orgId) || shipperOrgId.equals(orgId);
    }

    /** Cambia de estado si la transición está permitida ({@link BookingStatus#canChangeTo}). */
    void changeStatus(BookingStatus target) {
        if (!status.canChangeTo(target)) {
            throw new BusinessRuleException(
                    "No se puede pasar la reserva de '%s' a '%s'".formatted(status.value(), target.value()));
        }
        status = target;
    }

    public UUID getId() { return id; }
    public UUID getMatchId() { return matchId; }
    public UUID getOfferId() { return offerId; }
    public UUID getTripId() { return tripId; }
    public UUID getShipmentId() { return shipmentId; }
    public UUID getCarrierOrgId() { return carrierOrgId; }
    public UUID getShipperOrgId() { return shipperOrgId; }
    public int getPriceCents() { return priceCents; }
    public int getPlatformFeeCents() { return platformFeeCents; }
    public BookingStatus getStatus() { return status; }
    public String getTermsVersion() { return termsVersion; }
    public OffsetDateTime getConfirmedAt() { return confirmedAt; }
}
