package in.bhairavi.app.audit;

import java.util.Map;
import java.util.UUID;

/**
 * Public API of the audit module for actions that are not entity changes: LOGIN, LOGIN_FAILED, EXPORT,
 * VIEW_SENSITIVE, APPROVE (AUD-01). Entity changes are captured automatically by {@code AuditedEntity}.
 */
public interface AuditFacade {

    void record(String action, String entityType, UUID entityId, Map<String, Object> before,
            Map<String, Object> after);

    default void record(String action, String entityType, UUID entityId) {
        record(action, entityType, entityId, null, null);
    }
}
