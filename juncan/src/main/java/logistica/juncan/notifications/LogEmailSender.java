package logistica.juncan.notifications;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Sin servidor de correo: el aviso solo queda en el log (y en la bandeja de la plataforma). */
class LogEmailSender implements EmailSender {

    private static final Logger log = LoggerFactory.getLogger(LogEmailSender.class);

    @Override
    public void send(String to, String subject, String text) {
        log.info("Email sin enviar (no hay SPRING_MAIL_HOST) a {}: {}", to, subject);
    }
}
