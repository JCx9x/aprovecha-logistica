package logistica.juncan.bookings;

import java.util.UUID;
import org.springframework.web.multipart.MultipartFile;

/**
 * Dónde se guardan las fotos y firmas de las pruebas de recogida y entrega. La implementación
 * actual escribe en disco local ({@link LocalDeliveryProofStorage}); en AWS será un bucket S3
 * privado sin cambiar el servicio.
 */
public interface DeliveryProofStorage {

    /** Guarda el fichero y devuelve su ruta relativa (la que se guarda en {@code delivery_proofs}). */
    String store(UUID bookingId, MultipartFile file);

    /** Contenido de un fichero guardado con {@link #store}. */
    byte[] read(String path);
}
