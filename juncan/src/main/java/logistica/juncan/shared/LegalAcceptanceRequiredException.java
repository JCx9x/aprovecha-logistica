package logistica.juncan.shared;

/** La persona tiene condiciones legales vigentes sin aceptar: la API responde {@code 428}. */
public class LegalAcceptanceRequiredException extends RuntimeException {

    public LegalAcceptanceRequiredException() {
        super("Tienes que aceptar las condiciones legales vigentes para seguir usando JunCan");
    }
}
