package logistica.juncan.notifications;

import jakarta.validation.Valid;
import java.util.List;
import logistica.juncan.notifications.NotificationDtos.NotificationResponse;
import logistica.juncan.notifications.NotificationDtos.NotificationSettingsRequest;
import logistica.juncan.notifications.NotificationDtos.NotificationSettingsResponse;
import logistica.juncan.notifications.NotificationDtos.PushDeviceRequest;
import logistica.juncan.notifications.NotificationDtos.UnreadCountResponse;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Avisos del usuario actual (E10-2): bandeja, preferencias de email y push, y dispositivos de la app. */
@RestController
@RequestMapping("/api/me")
public class NotificationController {

    private final NotificationService service;

    public NotificationController(NotificationService service) {
        this.service = service;
    }

    @GetMapping("/notifications")
    public List<NotificationResponse> list(@RequestParam(defaultValue = "false") boolean unread) {
        return service.latest(unread);
    }

    @GetMapping("/notifications/unread-count")
    public UnreadCountResponse unreadCount() {
        return new UnreadCountResponse(service.unreadCount());
    }

    @PostMapping("/notifications/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void read(@PathVariable long id) {
        service.markRead(id);
    }

    @PostMapping("/notifications/read-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void readAll() {
        service.markAllRead();
    }

    @GetMapping("/notification-settings")
    public NotificationSettingsResponse settings() {
        return service.settings();
    }

    @PutMapping("/notification-settings")
    public NotificationSettingsResponse saveSettings(@Valid @RequestBody NotificationSettingsRequest request) {
        return service.saveSettings(request.emailEnabled(), request.pushEnabled());
    }

    @PostMapping("/push-devices")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void registerDevice(@Valid @RequestBody PushDeviceRequest request) {
        service.registerDevice(request.token(), request.platform());
    }

    /** El token va en el cuerpo (los de FCM llevan caracteres que no conviene poner en la ruta). */
    @PostMapping("/push-devices/unregister")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unregisterDevice(@Valid @RequestBody PushDeviceRequest request) {
        service.unregisterDevice(request.token());
    }
}
