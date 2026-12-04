package in.bhairavi.app.files.domain;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import in.bhairavi.app.shared.audit.AuditedEntity;

@Entity
@Table(name = "stored_file")
// "version" is the document version column (TRD); optimistic locking uses row_version.
@AttributeOverride(name = "version", column = @Column(name = "row_version", nullable = false))
public class StoredFile extends AuditedEntity {

    @Column(name = "s3_key", nullable = false, updatable = false)
    private String storageKey;

    @Column(name = "file_name", nullable = false)
    private String fileName;

    @Column(nullable = false)
    private String mime;

    @Column(nullable = false)
    private long size;

    @Column(name = "entity_type")
    private String entityType;

    @Column(name = "entity_id")
    private UUID entityId;

    @Column(name = "doc_type")
    private String docType;

    @Column(name = "version", nullable = false)
    private int docVersion;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    protected StoredFile() {
    }

    public StoredFile(String storageKey, String fileName, String mime, long size, String entityType, UUID entityId,
            String docType, int docVersion) {
        this.storageKey = storageKey;
        this.fileName = fileName;
        this.mime = mime;
        this.size = size;
        this.entityType = entityType;
        this.entityId = entityId;
        this.docType = docType;
        this.docVersion = docVersion;
    }

    public void markDeleted(Instant at) {
        this.deletedAt = at;
    }

    @Override
    public String auditEntityType() {
        return "FILE";
    }

    @Override
    public Map<String, Object> auditSnapshot() {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("fileName", fileName);
        s.put("mime", mime);
        s.put("size", size);
        s.put("entityType", entityType);
        s.put("entityId", entityId);
        s.put("docType", docType);
        s.put("docVersion", docVersion);
        s.put("deletedAt", deletedAt);
        return s;
    }

    public String getStorageKey() {
        return storageKey;
    }

    public String getFileName() {
        return fileName;
    }

    public String getMime() {
        return mime;
    }

    public long getSize() {
        return size;
    }

    public String getEntityType() {
        return entityType;
    }

    public UUID getEntityId() {
        return entityId;
    }

    public String getDocType() {
        return docType;
    }

    public int getDocVersion() {
        return docVersion;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }
}
