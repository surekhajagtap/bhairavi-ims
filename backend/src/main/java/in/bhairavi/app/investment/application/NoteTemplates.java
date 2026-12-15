package in.bhairavi.app.investment.application;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import in.bhairavi.app.audit.AuditFacade;
import in.bhairavi.app.shared.error.ApiException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** The editable wording of the investment note (INVT-06): Marathi clauses with {{placeholders}}, tagline, footer. */
@Component
public class NoteTemplates {

    public static final String NOTE_TEMPLATE_NOT_FOUND = "NOTE_TEMPLATE_NOT_FOUND";

    public record Template(String key, String language, String body, String hint, Instant updatedAt) {
    }

    private final JdbcClient jdbc;
    private final AuditFacade audit;
    private final Clock clock;

    NoteTemplates(JdbcClient jdbc, AuditFacade audit, Clock clock) {
        this.jdbc = jdbc;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<Template> list() {
        return jdbc.sql("SELECT template_key, language, body, hint, updated_at FROM note_template ORDER BY template_key, language")
                .query((rs, n) -> new Template(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4),
                        rs.getTimestamp(5).toInstant()))
                .list();
    }

    /** key → body (one language per key in R1). */
    @Transactional(readOnly = true)
    public Map<String, String> bodies() {
        Map<String, String> m = new LinkedHashMap<>();
        list().forEach(t -> m.put(t.key(), t.body()));
        return m;
    }

    /** Super Admin changes a wording; old and new text go to the activity log. */
    @Transactional
    public Template update(String key, String language, String body, UUID by) {
        Template old = list().stream().filter(t -> t.key().equals(key) && t.language().equals(language)).findFirst()
                .orElseThrow(() -> ApiException.notFound(NOTE_TEMPLATE_NOT_FOUND, "This note wording does not exist."));
        jdbc.sql("UPDATE note_template SET body = :body, updated_at = :at, updated_by = :by WHERE template_key = :k AND language = :l")
                .param("body", body.strip()).param("at", Timestamp.from(clock.instant())).param("by", by)
                .param("k", key).param("l", language).update();
        audit.record("UPDATE", "NOTE_TEMPLATE", null, Map.of("key", key, "body", old.body()), Map.of("key", key, "body", body.strip()));
        return list().stream().filter(t -> t.key().equals(key) && t.language().equals(language)).findFirst().orElseThrow();
    }

    /** Fills {{name}} placeholders; unknown ones stay visible so a typo in the wording is noticed. */
    public static String fill(String template, Map<String, String> values) {
        String out = template == null ? "" : template;
        for (Map.Entry<String, String> e : values.entrySet()) {
            out = out.replace("{{" + e.getKey() + "}}", e.getValue() == null ? "" : e.getValue());
        }
        return out;
    }
}
