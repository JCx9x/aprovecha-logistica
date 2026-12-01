package logistica.juncan.notifications;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.UUID;

public final class NotificationDtos {

    private NotificationDtos() {
    }

    /** {@code link}: ruta de la web a la que lleva el aviso. */
    public record NotificationResponse(long id, String kind, UUID orgId, String title, String body, String link,
            OffsetDateTime readAt, OffsetDateTime createdAt) {

        static NotificationResponse from(NotificationStore.StoredNotification n) {
            return new NotificationResponse(n.id(), n.kind().value(), n.orgId(), n.title(), n.body(), n.link(),
                    n.readAt(), n.createdAt());
        }
    }

    public record UnreadCountResponse(long count) {
    }

    public record NotificationSettingsRequest(@NotNull Boolean emailEnabled, @NotNull Boolean pushEnabled) {
    }

    public record NotificationSettingsResponse(boolean emailEnabled, boolean pushEnabled) {
    }

    /** Token de FCM que da la app móvil al registrarse para push. */
    public record PushDeviceRequest(
            @NotBlank @Size(max = 4096) String token,
            @NotNull @Pattern(regexp = "android|ios|web", message = "debe ser android, ios o web") String platform) {
    }
}
