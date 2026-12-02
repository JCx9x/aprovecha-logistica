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
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.locationtech.jts.geom.Point;

/**
 * Prueba de recogida o entrega de una reserva (E11-3): fotos, firma, nombre de quien entrega o
 * recibe, observaciones y posición. Los ficheros no van en la base de datos: las rutas apuntan a
 * {@link DeliveryProofStorage}.
 */
@Entity
@Table(name = "delivery_proofs")
public class DeliveryProof {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "booking_id", nullable = false)
    private UUID bookingId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ProofStage stage;

    @Column(name = "receiver_name")
    private String receiverName;

    @Column(name = "signature_path")
    private String signaturePath;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "photo_paths", nullable = false, columnDefinition = "text[]")
    private List<String> photoPaths = new ArrayList<>();

    private String remarks;

    @JdbcTypeCode(SqlTypes.GEOGRAPHY)
    @Column(columnDefinition = "geography(Point,4326)")
    private Point location;

    /** Identificador que pone la app para que un reenvío no registre la prueba dos veces. */
    @Column(name = "client_request_id")
    private UUID clientRequestId;

    /** Cuándo la registró el conductor (sin conexión, antes de que llegue al servidor). */
    @Column(name = "recorded_at", nullable = false)
    private OffsetDateTime recordedAt;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime createdAt;

    protected DeliveryProof() {
    }

    DeliveryProof(UUID bookingId, ProofStage stage, String receiverName, String signaturePath,
            List<String> photoPaths, String remarks, Point location, UUID clientRequestId,
            OffsetDateTime recordedAt) {
        this.bookingId = bookingId;
        this.stage = stage;
        this.receiverName = receiverName;
        this.signaturePath = signaturePath;
        this.photoPaths = new ArrayList<>(photoPaths);
        this.remarks = remarks;
        this.location = location;
        this.clientRequestId = clientRequestId;
        this.recordedAt = recordedAt;
    }

    public UUID getId() { return id; }
    public UUID getBookingId() { return bookingId; }
    public ProofStage getStage() { return stage; }
    public String getReceiverName() { return receiverName; }
    public String getSignaturePath() { return signaturePath; }
    public List<String> getPhotoPaths() { return List.copyOf(photoPaths); }
    public String getRemarks() { return remarks; }
    public Point getLocation() { return location; }
    public UUID getClientRequestId() { return clientRequestId; }
    public OffsetDateTime getRecordedAt() { return recordedAt; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
}
