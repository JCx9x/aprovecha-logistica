package logistica.juncan.shared;

/**
 * Petición bien formada que incumple una regla de negocio (p. ej. una carga que no cabe en el
 * vehículo o un cambio de estado no permitido). Responde {@code 422 Unprocessable Content}.
 */
public class BusinessRuleException extends RuntimeException {

    public BusinessRuleException(String message) {
        super(message);
    }
}
