package in.bhairavi.app.audit.infra;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import in.bhairavi.app.shared.web.PageResponse;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Component
public class AuditLogQuery {

    public record Entry(UUID id, Instant at, UUID actorId, String action, String entityType, UUID entityId,
            JsonNode before, JsonNode after, String ip, String device) {
    }

    private final JdbcClient jdbc;
    private final JsonMapper json;

    AuditLogQuery(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Transactional(readOnly = true)
    public PageResponse<Entry> search(Instant from, Instant to, UUID actorId, String entityType, UUID entityId,
            String action, int page, int size) {
        StringBuilder where = new StringBuilder(" WHERE 1=1");
        Map<String, Object> params = new LinkedHashMap<>();
        if (from != null) {
            where.append(" AND at >= :from");
            params.put("from", Timestamp.from(from));
        }
        if (to != null) {
            where.append(" AND at < :to");
            params.put("to", Timestamp.from(to));
        }
        if (actorId != null) {
            where.append(" AND actor_id = :actorId");
            params.put("actorId", actorId);
        }
        if (entityType != null && !entityType.isBlank()) {
            where.append(" AND entity_type = :entityType");
            params.put("entityType", entityType.trim().toUpperCase());
        }
        if (entityId != null) {
            where.append(" AND entity_id = :entityId");
            params.put("entityId", entityId);
        }
        if (action != null && !action.isBlank()) {
            where.append(" AND action = :action");
            params.put("action", action.trim().toUpperCase());
        }
        long total = jdbc.sql("SELECT count(*) FROM audit_log" + where).params(params).query(Long.class).single();
        params.put("limit", size);
        params.put("offset", (long) page * size);
        List<Entry> rows = new ArrayList<>(jdbc.sql("""
                SELECT id, at, actor_id, action, entity_type, entity_id, before_json::text AS before_json,
                       after_json::text AS after_json, ip, device
                FROM audit_log""" + where + " ORDER BY at DESC, id DESC LIMIT :limit OFFSET :offset")
                .params(params)
                .query((rs, n) -> new Entry(rs.getObject("id", UUID.class), rs.getTimestamp("at").toInstant(),
                        rs.getObject("actor_id", UUID.class), rs.getString("action"), rs.getString("entity_type"),
                        rs.getObject("entity_id", UUID.class), parse(rs.getString("before_json")),
                        parse(rs.getString("after_json")), rs.getString("ip"), rs.getString("device")))
                .list());
        int pages = (int) ((total + size - 1) / size);
        return new PageResponse<>(rows, page, size, total, pages);
    }

    private JsonNode parse(String text) {
        return text == null ? null : json.readTree(text);
    }
}
