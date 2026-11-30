package logistica.juncan.bookings;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;
import logistica.juncan.shared.NotFoundException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/** Fotos y firmas en disco local ({@code app.proofs.storage-dir}), una carpeta por reserva. */
@Component
public class LocalDeliveryProofStorage implements DeliveryProofStorage {

    private final Path root;

    public LocalDeliveryProofStorage(
            @Value("${app.proofs.storage-dir:${java.io.tmpdir}/juncan-proofs}") String storageDir) {
        this.root = Path.of(storageDir).toAbsolutePath().normalize();
    }

    @Override
    public String store(UUID bookingId, MultipartFile file) {
        Path directory = root.resolve(bookingId.toString()).normalize();
        Path target = directory.resolve(UUID.randomUUID() + extension(file.getContentType())).normalize();
        if (!target.startsWith(directory)) {
            throw new IllegalStateException("No se pudo preparar el almacenamiento de la prueba");
        }
        try {
            Files.createDirectories(directory);
            try (InputStream input = file.getInputStream()) {
                Files.copy(input, target, StandardCopyOption.REPLACE_EXISTING);
            }
            return root.relativize(target).toString().replace('\\', '/');
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo guardar la prueba", e);
        }
    }

    @Override
    public byte[] read(String path) {
        Path file = root.resolve(path).normalize();
        if (!file.startsWith(root) || !Files.isRegularFile(file)) {
            throw new NotFoundException("Fichero de la prueba", path);
        }
        try {
            return Files.readAllBytes(file);
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo leer la prueba", e);
        }
    }

    /** La extensión sale del tipo MIME (ya validado como imagen), no del nombre que manda el móvil. */
    private static String extension(String contentType) {
        if (contentType == null) return "";
        return switch (contentType.toLowerCase()) {
            case "image/jpeg" -> ".jpg";
            case "image/png" -> ".png";
            case "image/webp" -> ".webp";
            case "image/heic" -> ".heic";
            default -> "";
        };
    }
}
