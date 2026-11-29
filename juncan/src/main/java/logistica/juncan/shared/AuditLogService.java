package logistica.juncan.shared;

import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Registro de acciones sensibles en la tabla transversal {@code audit_log}. */
@Service
public class AuditLogService {

    private final JdbcTemplate jdbc;

    public AuditLogService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public void record(UUID actorId, String action, String entity, UUID entityId, Map<String, ?> data) {
        String payload = "{" + data.entrySet().stream()
                .map(entry -> quote(entry.getKey()) + ":" + jsonValue(entry.getValue()))
                .collect(Collectors.joining(",")) + "}";
        jdbc.update("""
                insert into audit_log (actor_id, action, entity, entity_id, data)
                values (?, ?, ?, ?, ?::jsonb)
                """, actorId, action, entity, entityId, payload);
    }

    private static String jsonValue(Object value) {
        return value instanceof Number || value instanceof Boolean
                ? value.toString()
                : quote(value == null ? null : value.toString());
    }

    private static String quote(String value) {
        if (value == null) return "null";
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\n", "\\n").replace("\r", "\\r") + "\"";
    }
}
