package logistica.juncan.notifications;

import java.util.Map;

/**
 * Envío de notificaciones push a un dispositivo. La implementación con FCM sirve para Android e
 * iOS (la app registra el token de Firebase); se puede sustituir por Amazon SNS sin tocar el
 * resto. Sin credenciales, solo se escribe en el log.
 */
public interface PushSender {

    enum Result {
        SENT,
        /** El token ya no vale (app desinstalada, token renovado): se borra el dispositivo. */
        INVALID_TOKEN,
        FAILED
    }

    Result send(String token, String title, String body, Map<String, String> data);
}
