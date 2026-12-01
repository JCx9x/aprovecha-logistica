package logistica.juncan.notifications;

import java.nio.file.Path;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.EnableAsync;
import tools.jackson.databind.ObjectMapper;

/**
 * Proveedores de los avisos. Email: SMTP si hay {@code SPRING_MAIL_HOST} (Mailpit en local, SES
 * por SMTP en AWS); si no, solo log. Push: FCM si hay {@code FCM_CREDENTIALS_FILE}; si no, solo log.
 */
@Configuration
@EnableAsync
class NotificationConfig {

    @Bean
    EmailSender emailSender(ObjectProvider<JavaMailSender> mail,
            @Value("${juncan.notifications.email.from}") String from) {
        JavaMailSender sender = mail.getIfAvailable();
        return sender == null ? new LogEmailSender() : new SmtpEmailSender(sender, from);
    }

    @Bean
    PushSender pushSender(@Value("${juncan.notifications.push.fcm.credentials-file:}") String credentialsFile,
            @Value("${juncan.notifications.push.fcm.base-url:https://fcm.googleapis.com}") String fcmBaseUrl,
            ObjectMapper json) {
        return credentialsFile.isBlank() ? new LogPushSender()
                : new FcmPushSender(Path.of(credentialsFile), fcmBaseUrl, json);
    }
}
