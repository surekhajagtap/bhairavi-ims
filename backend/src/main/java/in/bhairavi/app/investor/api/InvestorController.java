package in.bhairavi.app.investor.api;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import in.bhairavi.app.files.FileInfo;
import in.bhairavi.app.investor.api.InvestorDtos.DuplicateDto;
import in.bhairavi.app.investor.api.InvestorDtos.InvestorListItem;
import in.bhairavi.app.investor.api.InvestorDtos.InvestorRequest;
import in.bhairavi.app.investor.api.InvestorDtos.InvestorResponse;
import in.bhairavi.app.investor.api.InvestorDtos.SavedResponse;
import in.bhairavi.app.investor.application.InvestorService;
import in.bhairavi.app.investor.domain.Investor;
import in.bhairavi.app.shared.security.AuthUser;
import in.bhairavi.app.shared.security.CurrentUser;
import in.bhairavi.app.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/investors")
@Tag(name = "Investors")
class InvestorController {

    private final InvestorService investors;

    InvestorController(InvestorService investors) {
        this.investors = investors;
    }

    @Operation(summary = "Investors in my scope, newest first; q searches name, customer no. and mobile")
    @GetMapping
    @PreAuthorize("hasAuthority('INVESTOR:VIEW')")
    PageResponse<InvestorListItem> list(@RequestParam(required = false) String q,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return PageResponse.of(investors.list(CurrentUser.require(), q, pageable), InvestorListItem::of);
    }

    @Operation(summary = "Create an investor (INVR-01); response lists possible duplicates (INVR-02)")
    @PostMapping
    @PreAuthorize("hasAuthority('INVESTOR:CREATE')")
    ResponseEntity<SavedResponse> create(@Valid @RequestBody InvestorRequest req) {
        AuthUser actor = CurrentUser.require();
        InvestorService.Saved saved = investors.create(actor, req.toInput());
        return ResponseEntity.created(URI.create("/api/v1/investors/" + saved.investor().getId()))
                .body(saved(saved, actor));
    }

    @Operation(summary = "Possible duplicates by mobile or PAN (INVR-02), across all investors")
    @GetMapping("/duplicates")
    @PreAuthorize("hasAnyAuthority('INVESTOR:CREATE', 'INVESTOR:EDIT')")
    List<DuplicateDto> duplicates(@RequestParam(required = false) String mobile,
            @RequestParam(required = false) String pan, @RequestParam(required = false) UUID excludeId) {
        return investors.duplicates(mobile, pan, excludeId).stream().map(DuplicateDto::of).toList();
    }

    @Operation(summary = "One investor; Aadhaar/PAN/account masked unless PII:VIEW (INVR-05)")
    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('INVESTOR:VIEW')")
    InvestorResponse get(@PathVariable UUID id) {
        AuthUser actor = CurrentUser.require();
        Investor i = investors.get(actor, id);
        return InvestorResponse.of(i, actor);
    }

    @Operation(summary = "Update an investor (all fields; omit aadhaar/pan/bankAccount to keep them)")
    @PatchMapping("/{id}")
    @PreAuthorize("hasAuthority('INVESTOR:EDIT')")
    SavedResponse update(@PathVariable UUID id, @Valid @RequestBody InvestorRequest req) {
        AuthUser actor = CurrentUser.require();
        return saved(investors.update(actor, id, req.toInput()), actor);
    }

    @Operation(summary = "Documents of an investor, every version (INVR-03, INVR-06)")
    @GetMapping("/{id}/documents")
    @PreAuthorize("hasAuthority('INVESTOR:VIEW')")
    List<FileInfo> documents(@PathVariable UUID id) {
        return investors.documents(CurrentUser.require(), id);
    }

    @Operation(summary = "Upload a document (PDF/JPG/PNG, max 5 MB) as the next version of its type (INVR-03)")
    @PostMapping(path = "/{id}/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('INVESTOR:EDIT') and hasAuthority('FILE:UPLOAD')")
    ResponseEntity<FileInfo> upload(@PathVariable UUID id, @RequestParam String docType,
            @RequestPart("file") MultipartFile file) {
        FileInfo info = investors.uploadDocument(CurrentUser.require(), id, docType, file);
        return ResponseEntity.created(URI.create("/api/v1/files/" + info.id())).body(info);
    }

    @Operation(summary = "Delete a document (soft delete, kept in the activity log); the previous version becomes current")
    @DeleteMapping("/{id}/documents/{fileId}")
    @PreAuthorize("hasAuthority('INVESTOR:EDIT')")
    ResponseEntity<Void> deleteDocument(@PathVariable UUID id, @PathVariable UUID fileId) {
        investors.deleteDocument(CurrentUser.require(), id, fileId);
        return ResponseEntity.noContent().build();
    }

    private static SavedResponse saved(InvestorService.Saved s, AuthUser actor) {
        return new SavedResponse(InvestorResponse.of(s.investor(), actor),
                s.duplicates().stream().map(DuplicateDto::of).toList());
    }
}
