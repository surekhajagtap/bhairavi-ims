package in.bhairavi.app.shared.audit;

import java.util.Map;
import java.util.UUID;

/**
 * One audit entry. {@code before}/{@code after} are snapshots (null for create/delete or non-data actions).
 * Actions: CREATE, UPDATE, DELETE, and explicit ones such as LOGIN, LOGIN_FAILED, EXPORT, VIEW_SENSITIVE, APPROVE.
 */
public record AuditRecord(String action, String entityType, UUID entityId,
        Map<String, Object> before, Map<String, Object> after) {
}
