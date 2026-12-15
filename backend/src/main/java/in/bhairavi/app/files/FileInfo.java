package in.bhairavi.app.files;

import java.time.Instant;
import java.util.UUID;

/** Metadata of a stored file, for other modules. */
public record FileInfo(UUID id, String fileName, String mime, long size, String entityType, UUID entityId,
        String docType, int docVersion, Instant createdAt, String sha256) {
}
