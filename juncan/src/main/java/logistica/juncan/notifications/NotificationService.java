package logistica.juncan.notifications;

import java.util.List;
import logistica.juncan.notifications.NotificationDtos.NotificationResponse;
import logistica.juncan.notifications.NotificationDtos.NotificationSettingsResponse;
import logistica.juncan.notifications.NotificationStore.Settings;
import logistica.juncan.organizations.CurrentUserService;
import logistica.juncan.shared.NotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Bandeja de avisos, preferencias y dispositivos push del usuario actual. Cada uno solo ve lo suyo. */
@Service
@Transactional
public class NotificationService {

    static final int MAX_LIST = 50;

    private final NotificationStore store;
    private final CurrentUserService currentUser;

    NotificationService(NotificationStore store, CurrentUserService currentUser) {
        this.store = store;
        this.currentUser = currentUser;
    }

    public List<NotificationResponse> latest(boolean unreadOnly) {
        return store.latest(currentUser.currentUserId(), unreadOnly, MAX_LIST).stream()
                .map(NotificationResponse::from).toList();
    }

    public long unreadCount() {
        return store.unreadCount(currentUser.currentUserId());
    }

    public void markRead(long id) {
        if (!store.markRead(currentUser.currentUserId(), id)) {
            throw new NotFoundException("Aviso", id);
        }
    }

    public void markAllRead() {
        store.markAllRead(currentUser.currentUserId());
    }

    public NotificationSettingsResponse settings() {
        Settings s = store.settings(currentUser.currentUserId());
        return new NotificationSettingsResponse(s.emailEnabled(), s.pushEnabled());
    }

    public NotificationSettingsResponse saveSettings(boolean emailEnabled, boolean pushEnabled) {
        store.saveSettings(currentUser.currentUserId(), new Settings(emailEnabled, pushEnabled));
        return settings();
    }

    public void registerDevice(String token, String platform) {
        store.registerDevice(currentUser.currentUserId(), token.trim(), platform);
    }

    /** Baja del dispositivo (al cerrar sesión en la app). Si no es del usuario, {@code 404}. */
    public void unregisterDevice(String token) {
        if (!store.deleteDevice(currentUser.currentUserId(), token)) {
            throw new NotFoundException("Dispositivo", token);
        }
    }
}
