package in.bhairavi.app.shared.audit;

/**
 * Writes audit records in the caller's transaction. Implemented by the audit module.
 */
public interface AuditSink {

    void write(AuditRecord record);
}
