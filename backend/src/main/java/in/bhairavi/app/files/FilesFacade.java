package in.bhairavi.app.files;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.web.multipart.MultipartFile;

/** Public API of the files module. */
public interface FilesFacade {

    Optional<FileInfo> find(UUID fileId);

    /** The bytes of an active file (server side only, e.g. images printed into a PDF). */
    Optional<byte[]> content(UUID fileId);

    /** Short-lived download link; throws {@code FILE_NOT_FOUND} if the file does not exist. */
    FileLink downloadLink(UUID fileId);

    /**
     * Stores an upload linked to an entity as the next version of that document type (INVR-03). Validation of type
     * (PDF/JPG/PNG) and size (5 MB) as for {@code POST /files}. Call inside the caller's transaction.
     */
    FileInfo uploadFor(MultipartFile file, String entityType, UUID entityId, String docType);

    /**
     * Stores bytes made by the app (e.g. the investment note PDF) as the next version of an entity's document type,
     * with their SHA-256. Same type and size checks as uploads. Call inside the caller's transaction.
     */
    FileInfo storeFor(byte[] content, String fileName, String entityType, UUID entityId, String docType);

    /**
     * Soft-deletes one document of an entity (the row and the stored bytes are kept; the DELETE is audited).
     * Throws {@code FILE_NOT_FOUND} if the file does not exist, is already deleted or belongs to another entity.
     */
    void deleteFor(String entityType, UUID entityId, UUID fileId);

    /** Every version of every document of an entity, newest first within a type. */
    List<FileInfo> listFor(String entityType, UUID entityId);
}
