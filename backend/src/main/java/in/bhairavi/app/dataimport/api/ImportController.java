package in.bhairavi.app.dataimport.api;

import java.io.IOException;

import in.bhairavi.app.dataimport.application.ImportService;
import in.bhairavi.app.dataimport.application.ImportTemplate;
import in.bhairavi.app.shared.error.ApiException;
import in.bhairavi.app.shared.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/imports")
@Tag(name = "Data import")
class ImportController {

    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private final ImportService imports;
    private final ImportTemplate template;

    ImportController(ImportService imports, ImportTemplate template) {
        this.imports = imports;
        this.template = template;
    }

    @Operation(summary = "The Excel template with instructions (Super Admin)")
    @GetMapping(value = "/template.xlsx", produces = XLSX)
    @PreAuthorize("hasAuthority('IMPORT:RUN')")
    ResponseEntity<byte[]> template() {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"bhairavi-import-template.xlsx\"")
                .contentType(MediaType.parseMediaType(XLSX)).body(template.build());
    }

    @Operation(summary = "Check a filled template: every problem per sheet and row; nothing is saved")
    @PostMapping(value = "/check", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('IMPORT:RUN')")
    ImportService.Report check(@RequestPart("file") MultipartFile file) {
        return imports.check(CurrentUser.require(), bytes(file));
    }

    @Operation(summary = "Import a filled template: all rows are saved, or none if any row has a problem")
    @PostMapping(value = "/run", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('IMPORT:RUN')")
    ImportService.Report run(@RequestPart("file") MultipartFile file) {
        return imports.importAll(CurrentUser.require(), bytes(file));
    }

    private static byte[] bytes(MultipartFile file) {
        try {
            if (file.isEmpty()) {
                throw ApiException.badRequest(ImportService.IMPORT_FILE_INVALID, "The file is empty.");
            }
            return file.getBytes();
        } catch (IOException e) {
            throw ApiException.badRequest(ImportService.IMPORT_FILE_INVALID, "The file could not be read.");
        }
    }
}
