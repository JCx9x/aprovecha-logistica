package logistica.juncan.shared;

/** El usuario está autenticado pero no tiene permiso sobre el recurso. Responde {@code 403}. */
public class ForbiddenException extends RuntimeException {

    public ForbiddenException(String message) {
        super(message);
    }
}
