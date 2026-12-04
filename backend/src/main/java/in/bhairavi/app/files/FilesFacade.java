package in.bhairavi.app.files;

import java.util.Optional;
import java.util.UUID;

/** Public API of the files module. */
public interface FilesFacade {

    Optional<FileInfo> find(UUID fileId);

    /** Short-lived download link; throws {@code FILE_NOT_FOUND} if the file does not exist. */
    FileLink downloadLink(UUID fileId);
}
