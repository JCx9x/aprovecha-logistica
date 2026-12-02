package logistica.juncan.bookings;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import logistica.juncan.bookings.BookingDtos.BookingResponse;
import logistica.juncan.shared.BusinessRuleException;
import logistica.juncan.shared.GeoPoint;
import logistica.juncan.shared.NotFoundException;
import logistica.juncan.shipments.ShipmentService;
import logistica.juncan.trips.TripLoad;
import logistica.juncan.trips.TripService;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Recogida y entrega de una reserva con su prueba (E11-3). Solo las registra el transportista
 * (normalmente el conductor desde la app) con el viaje en curso:
 *
 * <ul>
 *   <li><b>Recogida</b>: al menos una foto (albarán o carga). Pasa la reserva a
 *       {@code picked_up} y, si el conductor lo consiente, abre el seguimiento GPS.</li>
 *   <li><b>Entrega</b>: firma y nombre de quien recibe. Pasa la reserva a {@code delivered}, la
 *       mercancía a {@code delivered} y cierra el seguimiento.</li>
 * </ul>
 *
 * En los dos casos se marca la llegada a la parada correspondiente si el conductor no lo hizo.
 *
 * <p>La app puede registrar la prueba sin conexión y enviarla al recuperar la cobertura: manda un
 * {@code clientRequestId} para que un reenvío no la registre dos veces (si ya existe, se devuelve la
 * reserva tal cual) y {@code recordedAt}, la hora a la que el conductor la registró en el móvil.
 */
@Service
@Transactional(readOnly = true)
public class DeliveryProofService {

    static final int MAX_PHOTOS = 6;
    private static final List<String> IMAGE_TYPES = List.of("image/jpeg", "image/png", "image/webp", "image/heic");

    /** Datos de texto de la prueba; los ficheros van aparte. */
    public record ProofForm(String receiverName, String remarks, Double lat, Double lon, boolean trackingConsent,
            UUID clientRequestId, OffsetDateTime recordedAt) {
    }

    /** Fichero de una prueba listo para descargar. */
    public record ProofFile(byte[] content, MediaType contentType) {
    }

    private final BookingService bookings;
    private final TrackingService tracking;
    private final DeliveryProofRepository proofs;
    private final DeliveryProofStorage storage;
    private final TripService trips;
    private final ShipmentService shipments;

    public DeliveryProofService(BookingService bookings, TrackingService tracking, DeliveryProofRepository proofs,
            DeliveryProofStorage storage, TripService trips, ShipmentService shipments) {
        this.bookings = bookings;
        this.tracking = tracking;
        this.proofs = proofs;
        this.storage = storage;
        this.trips = trips;
        this.shipments = shipments;
    }

    @Transactional
    public BookingResponse record(UUID orgId, UUID bookingId, ProofStage stage, ProofForm form,
            List<MultipartFile> photos, MultipartFile signature) {
        Booking booking = bookings.requireCarrierForUpdate(orgId, bookingId);
        // Reenvío de una prueba que ya llegó (la app no recibió la respuesta): no se repite nada.
        // El bloqueo de la reserva ordena dos envíos simultáneos; el índice único es la última red.
        if (form.clientRequestId() != null) {
            var existing = proofs.findByBookingIdAndClientRequestId(bookingId, form.clientRequestId());
            if (existing.isPresent()) {
                if (existing.get().getStage() != stage) {
                    throw new BusinessRuleException("Ese identificador ya se usó en otra prueba de esta reserva");
                }
                return bookings.get(orgId, bookingId);
            }
        }
        BookingStatus target = stage == ProofStage.PICKUP ? BookingStatus.PICKED_UP : BookingStatus.DELIVERED;
        if (!booking.getStatus().canChangeTo(target)) {
            throw new BusinessRuleException(stage == ProofStage.PICKUP
                    ? "La recogida de esta reserva ya está registrada"
                    : "Registra la recogida antes de la entrega");
        }
        List<MultipartFile> images = photos == null ? List.of()
                : photos.stream().filter(Objects::nonNull).filter(f -> !f.isEmpty()).toList();
        MultipartFile sign = signature == null || signature.isEmpty() ? null : signature;
        String receiverName = blankToNull(form.receiverName());
        validate(stage, images, sign, receiverName);
        GeoPoint location = location(form);
        OffsetDateTime recordedAt = recordedAt(form.recordedAt());

        TripLoad load = trips.findByIds(List.of(booking.getTripId())).getFirst().getLoads().stream()
                .filter(l -> booking.getId().equals(l.getBookingId())).findFirst()
                .orElseThrow(() -> new BusinessRuleException("La reserva no tiene carga en el viaje"));
        trips.markBookingStopReached(booking.getTripId(),
                (stage == ProofStage.PICKUP ? load.getPickupStop() : load.getDropoffStop()).getId(), recordedAt);

        List<String> photoPaths = new ArrayList<>();
        images.forEach(f -> photoPaths.add(storage.store(bookingId, f)));
        String signaturePath = sign == null ? null : storage.store(bookingId, sign);
        proofs.save(new DeliveryProof(bookingId, stage, receiverName, signaturePath, photoPaths,
                blankToNull(form.remarks()), location == null ? null : location.toPoint(), form.clientRequestId(),
                recordedAt));

        if (stage == ProofStage.PICKUP) {
            bookings.changeStatus(booking, target, "Recogida registrada por el conductor");
            if (form.trackingConsent()) {
                tracking.startFor(booking);
            }
        } else {
            bookings.changeStatus(booking, target, "Entrega registrada con firma de " + receiverName);
            shipments.markDelivered(booking.getShipmentId());
            tracking.endFor(booking);
        }
        proofs.flush();
        return bookings.get(orgId, bookingId);
    }

    /** Foto ({@code index} desde 0) o firma de una prueba, para cualquiera de las dos partes. */
    public ProofFile file(UUID orgId, UUID bookingId, UUID proofId, Integer photoIndex) {
        bookings.requireParty(orgId, bookingId);
        DeliveryProof proof = proofs.findByIdAndBookingId(proofId, bookingId)
                .orElseThrow(() -> new NotFoundException("Prueba", proofId));
        String path;
        if (photoIndex == null) {
            path = proof.getSignaturePath();
        } else {
            List<String> paths = proof.getPhotoPaths();
            path = photoIndex >= 0 && photoIndex < paths.size() ? paths.get(photoIndex) : null;
        }
        if (path == null) {
            throw new NotFoundException(photoIndex == null ? "Firma" : "Foto", proofId);
        }
        return new ProofFile(storage.read(path),
                MediaTypeFactory.getMediaType(path).orElse(MediaType.APPLICATION_OCTET_STREAM));
    }

    private static void validate(ProofStage stage, List<MultipartFile> images, MultipartFile signature,
            String receiverName) {
        if (images.size() > MAX_PHOTOS) {
            throw new BusinessRuleException("Como mucho %d fotos por prueba".formatted(MAX_PHOTOS));
        }
        for (MultipartFile f : images) requireImage(f, "Las fotos tienen que ser imágenes JPEG, PNG, WebP o HEIC");
        if (signature != null) requireImage(signature, "La firma tiene que ser una imagen PNG o JPEG");
        if (stage == ProofStage.PICKUP && images.isEmpty()) {
            throw new BusinessRuleException("Haz al menos una foto del albarán o de la carga");
        }
        if (stage == ProofStage.DROPOFF && (signature == null || receiverName == null)) {
            throw new BusinessRuleException("La entrega necesita la firma y el nombre de quien recibe");
        }
    }

    private static void requireImage(MultipartFile file, String message) {
        String type = file.getContentType();
        if (type == null || !IMAGE_TYPES.contains(type.toLowerCase())) {
            throw new BusinessRuleException(message);
        }
    }

    private static GeoPoint location(ProofForm form) {
        if (form.lat() == null && form.lon() == null) return null;
        if (form.lat() == null || form.lon() == null || Math.abs(form.lat()) > 90 || Math.abs(form.lon()) > 180) {
            throw new BusinessRuleException("La posición de la prueba no es válida");
        }
        return new GeoPoint(form.lat(), form.lon());
    }

    /**
     * Hora de registro: la del móvil si es pasada. Sin ella, o si es futura (reloj del móvil
     * adelantado), ahora. No se rechaza: una prueba guardada sin conexión no se debe perder por eso.
     */
    private static OffsetDateTime recordedAt(OffsetDateTime fromDevice) {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        return fromDevice == null || fromDevice.isAfter(now) ? now : fromDevice.withOffsetSameInstant(ZoneOffset.UTC);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
