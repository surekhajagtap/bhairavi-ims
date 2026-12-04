package in.bhairavi.app.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;
import java.util.UUID;

import in.bhairavi.app.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

/** AUD-02: audit_log is append-only; no edit or delete by anyone. */
class AuditLogAppendOnlyTest extends IntegrationTest {

    @Autowired
    AuditFacade audit;

    @Autowired
    JdbcTemplate appJdbc; // connects as the runtime role

    @Test
    void recordsExplicitActions() {
        UUID entityId = UUID.randomUUID();
        audit.record("EXPORT", "CHEQUE_REGISTER", entityId, null, Map.of("rows", 12));

        Map<String, Object> row = appJdbc.queryForMap(
                "select action, entity_type, after_json::text as after from audit_log where entity_id = ?", entityId);
        assertThat(row).containsEntry("action", "EXPORT").containsEntry("entity_type", "CHEQUE_REGISTER");
        assertThat((String) row.get("after")).contains("\"rows\": 12");
    }

    @Test
    void runtimeRoleCannotUpdateOrDeleteAuditRows() {
        UUID entityId = UUID.randomUUID();
        audit.record("EXPORT", "TEST", entityId);

        assertThatThrownBy(() -> appJdbc.update("update audit_log set action = 'X' where entity_id = ?", entityId))
                .isInstanceOf(DataAccessException.class).rootCause().hasMessageContaining("permission denied");
        assertThatThrownBy(() -> appJdbc.update("delete from audit_log where entity_id = ?", entityId))
                .isInstanceOf(DataAccessException.class).rootCause().hasMessageContaining("permission denied");
        assertThatThrownBy(() -> appJdbc.execute("truncate audit_log"))
                .isInstanceOf(DataAccessException.class).rootCause().hasMessageContaining("permission denied");
    }

    @Test
    void triggerBlocksChangesEvenForTheOwnerRole() throws SQLException {
        UUID entityId = UUID.randomUUID();
        audit.record("EXPORT", "TEST", entityId);

        try (Connection owner = ownerConnection(); Statement st = owner.createStatement()) {
            assertThatThrownBy(() -> st.executeUpdate(
                    "update audit_log set action = 'X' where entity_id = '" + entityId + "'"))
                    .hasMessageContaining("append-only");
            assertThatThrownBy(() -> st.executeUpdate("delete from audit_log where entity_id = '" + entityId + "'"))
                    .hasMessageContaining("append-only");
            assertThatThrownBy(() -> st.executeUpdate("truncate audit_log")).hasMessageContaining("append-only");
        }
        assertThat(appJdbc.queryForObject("select count(*) from audit_log where entity_id = ?", Long.class, entityId))
                .isEqualTo(1L);
    }
}
