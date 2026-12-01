package logistica.juncan.notifications;

/**
 * Envío de correo. En local va por SMTP a Mailpit; en AWS, SES tiene interfaz SMTP, así que basta
 * con cambiar {@code SPRING_MAIL_*}. Sin servidor de correo configurado, solo se escribe en el log.
 */
public interface EmailSender {

    void send(String to, String subject, String text);
}
