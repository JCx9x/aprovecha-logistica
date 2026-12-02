package logistica.juncan.bookings;

import jakarta.validation.Valid;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import logistica.juncan.bookings.BookingDtos.BookingResponse;
import logistica.juncan.bookings.BookingDtos.CancelBookingRequest;
import logistica.juncan.bookings.BookingDtos.IncidentResponse;
import logistica.juncan.bookings.BookingDtos.OpenIncidentRequest;
import logistica.juncan.bookings.BookingDtos.StartTrackingRequest;
import logistica.juncan.bookings.BookingDtos.TrackingResponse;
import logistica.juncan.bookings.DeliveryProofService.ProofFile;
import logistica.juncan.bookings.DeliveryProofService.ProofForm;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Reservas de la empresa (E9) y su operación (E11): recogida y entrega con prueba y seguimiento
 * GPS. Solo las ven sus dos partes; para cualquier otra, {@code 404}.
 */
@RestController
@RequestMapping("/api/organizations/{orgId}/bookings")
public class BookingController {

    private final BookingService service;
    private final DeliveryProofService proofs;
    private final TrackingService tracking;
    private final IncidentService incidents;

    public BookingController(BookingService service, DeliveryProofService proofs, TrackingService tracking,
            IncidentService incidents) {
        this.service = service;
        this.incidents = incidents;
        this.proofs = proofs;
        this.tracking = tracking;
    }

    @GetMapping
    public List<BookingResponse> list(@PathVariable UUID orgId,
            @RequestParam(required = false) BookingStatus status, @RequestParam(required = false) UUID matchId) {
        return service.findByParty(orgId, status, matchId);
    }

    @GetMapping("/{bookingId}")
    public BookingResponse get(@PathVariable UUID orgId, @PathVariable UUID bookingId) {
        return service.get(orgId, bookingId);
    }

    /** Cancelación antes de la recogida con la política de reembolso (E9-4); el cuerpo es opcional. */
    @PostMapping("/{bookingId}/cancel")
    public BookingResponse cancel(@PathVariable UUID orgId, @PathVariable UUID bookingId,
            @Valid @RequestBody(required = false) CancelBookingRequest request) {
        return service.cancel(orgId, bookingId, request == null ? null : request.reason());
    }

    /** Abre una incidencia que retiene la transferencia al transportista hasta que se resuelva (E11-4). */
    @PostMapping("/{bookingId}/incidents")
    @ResponseStatus(HttpStatus.CREATED)
    public IncidentResponse openIncident(@PathVariable UUID orgId, @PathVariable UUID bookingId,
            @Valid @RequestBody OpenIncidentRequest request) {
        return incidents.open(orgId, bookingId, request);
    }

    /**
     * Recogida con fotos (multipart); {@code trackingConsent=true} activa el seguimiento GPS. Con
     * {@code clientRequestId} un reenvío no la registra dos veces; {@code recordedAt} (ISO 8601) es
     * cuándo se registró en el móvil si se envía más tarde por falta de cobertura.
     */
    @PostMapping(path = "/{bookingId}/pickup", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public BookingResponse pickup(@PathVariable UUID orgId, @PathVariable UUID bookingId,
            @RequestParam(required = false) List<MultipartFile> photos,
            @RequestParam(required = false) MultipartFile signature,
            @RequestParam(required = false) String receiverName, @RequestParam(required = false) String remarks,
            @RequestParam(required = false) Double lat, @RequestParam(required = false) Double lon,
            @RequestParam(defaultValue = "false") boolean trackingConsent,
            @RequestParam(required = false) UUID clientRequestId,
            @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE_TIME) OffsetDateTime recordedAt) {
        return proofs.record(orgId, bookingId, ProofStage.PICKUP,
                new ProofForm(receiverName, remarks, lat, lon, trackingConsent, clientRequestId, recordedAt),
                photos, signature);
    }

    /** Entrega con firma y nombre de quien recibe (multipart); cierra el seguimiento. Igual que la recogida. */
    @PostMapping(path = "/{bookingId}/dropoff", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public BookingResponse dropoff(@PathVariable UUID orgId, @PathVariable UUID bookingId,
            @RequestParam(required = false) List<MultipartFile> photos,
            @RequestParam(required = false) MultipartFile signature,
            @RequestParam(required = false) String receiverName, @RequestParam(required = false) String remarks,
            @RequestParam(required = false) Double lat, @RequestParam(required = false) Double lon,
            @RequestParam(required = false) UUID clientRequestId,
            @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE_TIME) OffsetDateTime recordedAt) {
        return proofs.record(orgId, bookingId, ProofStage.DROPOFF,
                new ProofForm(receiverName, remarks, lat, lon, false, clientRequestId, recordedAt), photos, signature);
    }

    @GetMapping("/{bookingId}/proofs/{proofId}/photos/{index}")
    public ResponseEntity<byte[]> photo(@PathVariable UUID orgId, @PathVariable UUID bookingId,
            @PathVariable UUID proofId, @PathVariable int index) {
        return file(proofs.file(orgId, bookingId, proofId, index));
    }

    @GetMapping("/{bookingId}/proofs/{proofId}/signature")
    public ResponseEntity<byte[]> signature(@PathVariable UUID orgId, @PathVariable UUID bookingId,
            @PathVariable UUID proofId) {
        return file(proofs.file(orgId, bookingId, proofId, null));
    }

    @GetMapping("/{bookingId}/tracking")
    public TrackingResponse tracking(@PathVariable UUID orgId, @PathVariable UUID bookingId) {
        return tracking.status(orgId, bookingId);
    }

    @PostMapping("/{bookingId}/tracking")
    public TrackingResponse startTracking(@PathVariable UUID orgId, @PathVariable UUID bookingId,
            @Valid @RequestBody StartTrackingRequest request) {
        return tracking.start(orgId, bookingId, request.consent());
    }

    @PostMapping("/{bookingId}/tracking/stop")
    public TrackingResponse stopTracking(@PathVariable UUID orgId, @PathVariable UUID bookingId) {
        return tracking.stop(orgId, bookingId);
    }

    private static ResponseEntity<byte[]> file(ProofFile file) {
        return ResponseEntity.ok().contentType(file.contentType()).cacheControl(CacheControl.noStore())
                .body(file.content());
    }
}
