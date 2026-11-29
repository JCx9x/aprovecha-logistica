package logistica.juncan.verification;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/** Almacenamiento temporal local, sustituible por un adaptador S3 sin cambiar el servicio. */
@Component
public class LocalVerificationDocumentStorage implements VerificationDocumentStorage {

    private final Path root;

    public LocalVerificationDocumentStorage(
            @Value("${app.verification.storage-dir:${java.io.tmpdir}/juncan-verification}") String storageDir) {
        this.root = Path.of(storageDir).toAbsolutePath().normalize();
    }

    @Override
    public String store(UUID orgId, MultipartFile file) {
        String extension = extension(file.getOriginalFilename());
        Path directory = root.resolve(orgId.toString()).normalize();
        Path target = directory.resolve(UUID.randomUUID() + extension).normalize();
        if (!target.startsWith(directory)) {
            throw new IllegalStateException("No se pudo preparar el almacenamiento del documento");
        }
        try {
            Files.createDirectories(directory);
            try (InputStream input = file.getInputStream()) {
                Files.copy(input, target, StandardCopyOption.REPLACE_EXISTING);
            }
            return root.relativize(target).toString().replace('\\', '/');
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo guardar el documento", e);
        }
    }

    private static String extension(String originalFilename) {
        if (originalFilename == null) return "";
        String name = Path.of(originalFilename).getFileName().toString();
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) return "";
        String extension = name.substring(dot).toLowerCase();
        return extension.matches("\\.[a-z0-9]{1,10}") ? extension : "";
    }
}
