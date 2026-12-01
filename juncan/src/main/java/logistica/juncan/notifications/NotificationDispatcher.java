package logistica.juncan.notifications;

import java.util.List;
import java.util.Map;
import logistica.juncan.notifications.NotificationStore.Recipient;
import logistica.juncan.notifications.NotificationStore.Settings;
import logistica.juncan.notifications.NotificationStore.StoredNotification;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/**
 * Manda por email y push los avisos ya guardados, en segundo plano para no alargar la petición
 * que los provocó. Un fallo del proveedor se registra y no se reintenta: el aviso sigue en la
 * bandeja. Los tokens que el proveedor da por caducados se borran.
 */
@Component
class NotificationDispatcher {

    private static final Logger log = LoggerFactory.getLogger(NotificationDispatcher.class);
    /** Email provisional de usuarios cuyo token no traía correo (ver CurrentUserService). */
    private static final String PLACEHOLDER_EMAIL_DOMAIN = "@sin-email.invalid";

    private final NotificationStore store;
    private final EmailSender email;
    private final PushSender push;
    private final String webBaseUrl;

    NotificationDispatcher(NotificationStore store, EmailSender email, PushSender push,
            @Value("${juncan.notifications.web-base-url:http://localhost:5173}") String webBaseUrl) {
        this.store = store;
        this.email = email;
        this.push = push;
        this.webBaseUrl = webBaseUrl.replaceAll("/+$", "");
    }

    @Async
    public void deliver(List<Long> ids) {
        for (Long id : ids) {
            try {
                store.find(id).ifPresent(this::deliver);
            } catch (RuntimeException e) {
                log.error("No se pudo enviar el aviso {}", id, e);
            }
        }
    }

    private void deliver(StoredNotification n) {
        Settings settings = store.settings(n.userId());
        if (n.kind().sendsEmail() && settings.emailEnabled()) {
            store.recipient(n.userId()).map(Recipient::email)
                    .filter(address -> !address.endsWith(PLACEHOLDER_EMAIL_DOMAIN))
                    .ifPresent(address -> sendEmail(n, address));
        }
        if (settings.pushEnabled()) {
            sendPush(n);
        }
    }

    private void sendEmail(StoredNotification n, String address) {
        try {
            email.send(address, "JunCan · " + n.title(), """
                    %s

                    Ábrelo en JunCan: %s%s

                    --
                    Recibes este correo porque gestionas una empresa en JunCan. Puedes desactivar los
                    avisos por email desde la campana de avisos de la web.
                    """.formatted(n.body(), webBaseUrl, n.link()));
            store.markEmailSent(n.id());
        } catch (RuntimeException e) {
            log.warn("No se pudo enviar el email del aviso {}", n.id(), e);
        }
    }

    private void sendPush(StoredNotification n) {
        boolean sent = false;
        Map<String, String> data = Map.of("kind", n.kind().value(), "link", n.link(),
                "notificationId", String.valueOf(n.id()));
        for (String token : store.deviceTokens(n.userId())) {
            PushSender.Result result = push.send(token, n.title(), n.body(), data);
            if (result == PushSender.Result.INVALID_TOKEN) {
                store.deleteDevice(token);
            }
            sent |= result == PushSender.Result.SENT;
        }
        if (sent) {
            store.markPushSent(n.id());
        }
    }
}
