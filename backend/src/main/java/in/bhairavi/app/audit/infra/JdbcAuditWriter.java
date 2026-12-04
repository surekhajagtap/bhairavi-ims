package in.bhairavi.app.audit.infra;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.Map;
import java.util.UUID;

import in.bhairavi.app.audit.AuditFacade;
import in.bhairavi.app.shared.audit.AuditRecord;
import in.bhairavi.app.shared.audit.AuditSink;
import in.bhairavi.app.shared.context.RequestMeta;
import in.bhairavi.app.shared.id.UuidV7;
import in.bhairavi.app.shared.security.CurrentActor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * Inserts audit rows with plain JDBC so it can run during a JPA flush, on the same connection and transaction.
 * The runtime DB role has INSERT/SELECT only on this table, and a trigger rejects UPDATE/DELETE (AUD-02).
 */
@Component
class JdbcAuditWriter implements AuditSink, AuditFacade {

    private static final String INSERT = """
            INSERT INTO audit_log (id, at, actor_id, action, entity_type, entity_id, before_json, after_json,
                                   ip, device, request_id)
            VALUES (:id, :at, :actorId, :action, :entityType, :entityId, CAST(:before AS jsonb),
                    CAST(:after AS jsonb), :ip, :device, :requestId)
            """;

    private final JdbcClient jdbc;
    private final JsonMapper json;
    private final Clock clock;

    JdbcAuditWriter(JdbcClient jdbc, JsonMapper json, Clock clock) {
        this.jdbc = jdbc;
        this.json = json;
        this.clock = clock;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void write(AuditRecord record) {
        insert(record);
    }

    @Override
    @Transactional
    public void record(String action, String entityType, UUID entityId, Map<String, Object> before,
            Map<String, Object> after) {
        insert(new AuditRecord(action, entityType, entityId, before, after));
    }

    private void insert(AuditRecord record) {
        RequestMeta meta = RequestMeta.current().orElse(null);
        jdbc.sql(INSERT)
                .param("id", UuidV7.next())
                .param("at", Timestamp.from(clock.instant()))
                .param("actorId", CurrentActor.userId().orElse(null))
                .param("action", record.action())
                .param("entityType", record.entityType())
                .param("entityId", record.entityId())
                .param("before", toJson(record.before()))
                .param("after", toJson(record.after()))
                .param("ip", meta == null ? null : meta.ip())
                .param("device", meta == null ? null : meta.device())
                .param("requestId", meta == null ? null : meta.requestId())
                .update();
    }

    private String toJson(Map<String, Object> snapshot) {
        return snapshot == null ? null : json.writeValueAsString(snapshot);
    }
}
