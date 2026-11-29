package logistica.juncan.verification;

import java.util.UUID;
import org.springframework.web.multipart.MultipartFile;

/** Abstracción del almacenamiento; la implementación actual guarda ficheros en disco local. */
public interface VerificationDocumentStorage {

    String store(UUID orgId, MultipartFile file);
}
