package logistica.juncan.notifications;

import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Sin credenciales de FCM: el push solo queda en el log. */
class LogPushSender implements PushSender {

    private static final Logger log = LoggerFactory.getLogger(LogPushSender.class);

    @Override
    public Result send(String token, String title, String body, Map<String, String> data) {
        log.info("Push sin enviar (no hay FCM_CREDENTIALS_FILE) a {}…: {}", token.substring(0, Math.min(8, token.length())),
                title);
        return Result.SENT;
    }
}
