package logistica.juncan.notifications;

/**
 * Tipos de aviso (columna {@code notifications.kind}). {@code email}: además de la bandeja y el
 * push, se manda por correo; los mensajes del chat solo van por push para no llenar el buzón.
 */
public enum NotificationKind {
    OFFER_RECEIVED("offer_received", true),
    OFFER_ACCEPTED("offer_accepted", true),
    OFFER_REJECTED("offer_rejected", true),
    BOOKING_PAID("booking_paid", true),
    BOOKING_PICKED_UP("booking_picked_up", true),
    BOOKING_DELIVERED("booking_delivered", true),
    PAYMENT_RELEASED("payment_released", true),
    BOOKING_CANCELLED("booking_cancelled", true),
    INCIDENT_OPENED("incident_opened", true),
    INCIDENT_RESOLVED("incident_resolved", true),
    MATCH_PROPOSED("match_proposed", true),
    TRIP_ASSIGNED("trip_assigned", true),
    CHAT_MESSAGE("chat_message", false);

    private final String value;
    private final boolean email;

    NotificationKind(String value, boolean email) {
        this.value = value;
        this.email = email;
    }

    public String value() {
        return value;
    }

    public boolean sendsEmail() {
        return email;
    }

    public static NotificationKind fromValue(String value) {
        for (NotificationKind k : values()) {
            if (k.value.equals(value)) return k;
        }
        throw new IllegalArgumentException("Tipo de aviso desconocido: " + value);
    }
}
