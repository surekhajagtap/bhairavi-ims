package in.bhairavi.app.shared.audit;

import java.util.Map;

import jakarta.persistence.EntityListeners;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.Transient;

import in.bhairavi.app.shared.jpa.BaseEntity;

/**
 * Entity whose every create, update and delete is written to {@code audit_log} with before/after values (AUD-01).
 * Subclasses decide what goes into the snapshot; PII must be masked there (never store raw Aadhaar/PAN in the log).
 */
@MappedSuperclass
@EntityListeners(AuditEntityListener.class)
public abstract class AuditedEntity extends BaseEntity {

    @Transient
    private Map<String, Object> auditLoadedState;

    /** Entity type name used in the audit log, e.g. "INVESTOR". */
    public abstract String auditEntityType();

    /** Business fields to record. Use masked values for PII. */
    public abstract Map<String, Object> auditSnapshot();

    Map<String, Object> auditLoadedState() {
        return auditLoadedState;
    }

    void auditLoadedState(Map<String, Object> state) {
        this.auditLoadedState = state;
    }
}
