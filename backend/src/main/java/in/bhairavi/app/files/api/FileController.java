package in.bhairavi.app.files.api;

import java.net.URI;
import java.util.UUID;

import in.bhairavi.app.files.FileInfo;
import in.bhairavi.app.files.FileLink;
import in.bhairavi.app.files.application.FileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/files")
@Tag(name = "Files")
class FileController {

    private final FileService files;

    FileController(FileService files) {
        this.files = files;
    }

    @Operation(summary = "Upload a PDF, JPG or PNG (max 5 MB); returns the file id")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('FILE:UPLOAD')")
    ResponseEntity<FileInfo> upload(@RequestPart("file") MultipartFile file,
            @RequestParam(required = false) String entityType,
            @RequestParam(required = false) UUID entityId,
            @RequestParam(required = false) String docType) {
        FileInfo info = files.upload(file, entityType, entityId, docType);
        return ResponseEntity.created(URI.create("/api/v1/files/" + info.id())).body(info);
    }

    @Operation(summary = "Short-lived download link (5 minutes)")
    @GetMapping("/{id}/url")
    @PreAuthorize("hasAuthority('FILE:VIEW')")
    FileLink url(@PathVariable UUID id) {
        return files.downloadLink(id);
    }
}
