package logistica.juncan.payments;

/** Stripe ha rechazado o no ha respondido a una llamada. La API responde {@code 502}. */
public class PaymentProviderException extends RuntimeException {

    public PaymentProviderException(String message, Throwable cause) {
        super(message, cause);
    }
}
