package in.bhairavi.app.files.api;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.UUID;

import in.bhairavi.app.files.application.FileService;
import in.bhairavi.app.files.infra.LocalFileStorage;
import in.bhairavi.app.files.infra.StoredFileRepository;
import in.bhairavi.app.shared.error.ApiException;
import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Serves dev-storage files for signed links only (stand-in for S3 presigned URLs). Public path; the HMAC signature
 * and expiry are the authorization. Not registered when S3 storage is used.
 */
@Hidden
@RestController
@ConditionalOnProperty(name = "bhairavi.files.storage", havingValue = "LOCAL", matchIfMissing = true)
class LocalFileDownloadController {

    private final LocalFileStorage storage;
    private final StoredFileRepository repository;
    private final Clock clock;

    LocalFileDownloadController(LocalFileStorage storage, StoredFileRepository repository, Clock clock) {
        this.storage = storage;
        this.repository = repository;
        this.clock = clock;
    }

    @GetMapping(LocalFileStorage.DOWNLOAD_PATH + "{id}")
    ResponseEntity<byte[]> download(@PathVariable UUID id, @RequestParam long expires, @RequestParam String sig) {
        if (!storage.verify(id, expires, sig, clock.instant())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FILE_LINK_INVALID", "This link is invalid or has expired.");
        }
        var file = repository.findActive(id)
                .orElseThrow(() -> ApiException.notFound(FileService.FILE_NOT_FOUND, "File not found."));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.getMime()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline()
                        .filename(file.getFileName(), StandardCharsets.UTF_8).build().toString())
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                .header("X-Content-Type-Options", "nosniff")
                .body(storage.read(file.getStorageKey()));
    }
}
