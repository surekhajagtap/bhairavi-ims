package in.bhairavi.app.files.infra;

import java.time.Instant;
import java.util.UUID;

/** Where file bytes live. S3 in production, a local folder in dev. */
public interface FileStorage {

    void put(String key, byte[] content, String mime);

    /** The stored bytes (e.g. the stamp image printed on the investment note). */
    byte[] get(String key);

    /** A URL that lets the holder download the file until {@code expiresAt}. */
    String downloadUrl(UUID fileId, String key, String fileName, String mime, Instant expiresAt);
}
