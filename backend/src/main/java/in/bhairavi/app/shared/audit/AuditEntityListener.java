package in.bhairavi.app.shared.audit;

import java.util.Map;
import java.util.Objects;

import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.PostRemove;
import jakarta.persistence.PostUpdate;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * JPA listener that writes CREATE / UPDATE / DELETE audit rows inside the same transaction as the change.
 * Setting {@code deleted_at} (soft delete) is recorded as DELETE.
 */
@Component
public class AuditEntityListener {

    static final String DELETED_AT = "deletedAt";

    private final ObjectProvider<AuditSink> sink;

    public AuditEntityListener(ObjectProvider<AuditSink> sink) {
        this.sink = sink;
    }

    @PostLoad
    void loaded(AuditedEntity entity) {
        entity.auditLoadedState(entity.auditSnapshot());
    }

    @PostPersist
    void created(AuditedEntity entity) {
        Map<String, Object> after = entity.auditSnapshot();
        write(new AuditRecord("CREATE", entity.auditEntityType(), entity.getId(), null, after));
        entity.auditLoadedState(after);
    }

    @PostUpdate
    void updated(AuditedEntity entity) {
        Map<String, Object> before = entity.auditLoadedState();
        Map<String, Object> after = entity.auditSnapshot();
        if (Objects.equals(before, after)) {
            return; // only technical columns changed
        }
        boolean softDeleted = before != null && before.get(DELETED_AT) == null && after.get(DELETED_AT) != null;
        write(new AuditRecord(softDeleted ? "DELETE" : "UPDATE", entity.auditEntityType(), entity.getId(),
                before, after));
        entity.auditLoadedState(after);
    }

    @PostRemove
    void removed(AuditedEntity entity) {
        write(new AuditRecord("DELETE", entity.auditEntityType(), entity.getId(), entity.auditLoadedState(), null));
    }

    private void write(AuditRecord record) {
        sink.getObject().write(record);
    }
}
