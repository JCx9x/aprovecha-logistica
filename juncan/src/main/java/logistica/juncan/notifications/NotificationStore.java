package logistica.juncan.notifications;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.ObjectMapper;

/**
 * Acceso a {@code notifications}, {@code notification_settings} y {@code push_devices}. Va con
 * {@link JdbcTemplate} y no con entidades JPA porque el contenido del aviso se guarda en
 * {@code payload jsonb} ({@code title}, {@code body}, {@code link}).
 */
@Repository
class NotificationStore {

    /** Aviso guardado. {@code link} es una ruta de la web ({@code /operaciones/…}). */
    record StoredNotification(long id, UUID userId, UUID orgId, NotificationKind kind, String title, String body,
            String link, OffsetDateTime readAt, OffsetDateTime createdAt) {
    }

    record Settings(boolean emailEnabled, boolean pushEnabled) {
    }

    record Recipient(UUID userId, String email) {
    }

    private static final String COLUMNS = """
            id, user_id, org_id, kind, payload->>'title' as title, payload->>'body' as body,
            payload->>'link' as link, read_at, created_at
            """;

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    NotificationStore(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    long insert(UUID userId, UUID orgId, NotificationKind kind, String title, String body, String link) {
        String payload = json.writeValueAsString(Map.of("title", title, "body", body, "link", link));
        return jdbc.queryForObject("""
                insert into notifications (user_id, org_id, kind, payload) values (?, ?, ?, ?::jsonb) returning id
                """, Long.class, userId, orgId, kind.value(), payload);
    }

    Optional<StoredNotification> find(long id) {
        return jdbc.query("select " + COLUMNS + " from notifications where id = ?", this::map, id).stream()
                .findFirst();
    }

    List<StoredNotification> latest(UUID userId, boolean unreadOnly, int limit) {
        return jdbc.query("select " + COLUMNS + " from notifications where user_id = ?"
                + (unreadOnly ? " and read_at is null" : "") + " order by id desc limit ?", this::map, userId, limit);
    }

    long unreadCount(UUID userId) {
        return jdbc.queryForObject("select count(*) from notifications where user_id = ? and read_at is null",
                Long.class, userId);
    }

    boolean markRead(UUID userId, long id) {
        return jdbc.update("update notifications set read_at = coalesce(read_at, now()) where id = ? and user_id = ?",
                id, userId) > 0;
    }

    void markAllRead(UUID userId) {
        jdbc.update("update notifications set read_at = now() where user_id = ? and read_at is null", userId);
    }

    void markEmailSent(long id) {
        jdbc.update("update notifications set email_sent_at = now() where id = ?", id);
    }

    void markPushSent(long id) {
        jdbc.update("update notifications set push_sent_at = now() where id = ?", id);
    }

    Optional<Recipient> recipient(UUID userId) {
        return jdbc.query("select id, email from users where id = ?",
                (rs, n) -> new Recipient(rs.getObject("id", UUID.class), rs.getString("email")), userId)
                .stream().findFirst();
    }

    // --- Preferencias ---

    Settings settings(UUID userId) {
        return jdbc.query("select email_enabled, push_enabled from notification_settings where user_id = ?",
                        (rs, n) -> new Settings(rs.getBoolean(1), rs.getBoolean(2)), userId)
                .stream().findFirst().orElse(new Settings(true, true));
    }

    void saveSettings(UUID userId, Settings settings) {
        jdbc.update("""
                insert into notification_settings (user_id, email_enabled, push_enabled) values (?, ?, ?)
                on conflict (user_id) do update
                  set email_enabled = excluded.email_enabled, push_enabled = excluded.push_enabled, updated_at = now()
                """, userId, settings.emailEnabled(), settings.pushEnabled());
    }

    // --- Dispositivos ---

    /** Alta o renovación del token; si estaba a nombre de otro usuario (móvil compartido), pasa a este. */
    void registerDevice(UUID userId, String token, String platform) {
        jdbc.update("""
                insert into push_devices (user_id, token, platform) values (?, ?, ?)
                on conflict (token) do update
                  set user_id = excluded.user_id, platform = excluded.platform, last_seen_at = now()
                """, userId, token, platform);
    }

    boolean deleteDevice(UUID userId, String token) {
        return jdbc.update("delete from push_devices where token = ? and user_id = ?", token, userId) > 0;
    }

    void deleteDevice(String token) {
        jdbc.update("delete from push_devices where token = ?", token);
    }

    List<String> deviceTokens(UUID userId) {
        return jdbc.queryForList("select token from push_devices where user_id = ? order by last_seen_at desc",
                String.class, userId);
    }

    private StoredNotification map(ResultSet rs, int n) throws SQLException {
        return new StoredNotification(rs.getLong("id"), rs.getObject("user_id", UUID.class),
                rs.getObject("org_id", UUID.class), NotificationKind.fromValue(rs.getString("kind")),
                rs.getString("title"), rs.getString("body"), rs.getString("link"),
                rs.getObject("read_at", OffsetDateTime.class), rs.getObject("created_at", OffsetDateTime.class));
    }

}
