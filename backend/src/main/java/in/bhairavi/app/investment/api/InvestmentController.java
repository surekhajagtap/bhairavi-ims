package in.bhairavi.app.investment.api;

import java.net.URI;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import jakarta.validation.Valid;

import in.bhairavi.app.investment.api.InvestmentDtos.InvestmentListItem;
import in.bhairavi.app.investment.api.InvestmentDtos.InvestmentRequest;
import in.bhairavi.app.investment.api.InvestmentDtos.InvestmentResponse;
import in.bhairavi.app.investment.api.InvestmentDtos.OverrideRequest;
import in.bhairavi.app.investment.api.InvestmentDtos.PreviewResponse;
import in.bhairavi.app.investment.api.InvestmentDtos.ReasonRequest;
import in.bhairavi.app.investment.api.InvestmentDtos.TermsRequest;
import in.bhairavi.app.investment.api.InvestmentDtos.UpdateInvestmentRequest;
import in.bhairavi.app.investment.application.InvestmentService;
import in.bhairavi.app.investment.domain.Investment;
import in.bhairavi.app.investment.domain.InvestmentStatus;
import in.bhairavi.app.investor.InvestorRef;
import in.bhairavi.app.shared.security.CurrentUser;
import in.bhairavi.app.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/investments")
@Tag(name = "Investments")
class InvestmentController {

    private final in.bhairavi.app.investment.application.InvestmentNoteService notes;

    private final InvestmentService investments;

    InvestmentController(InvestmentService investments,
            in.bhairavi.app.investment.application.InvestmentNoteService notes) {
        this.notes = notes;
        this.investments = investments;
    }

    @Operation(summary = "Calculate payout, schedule and maturity without saving (INVT-02 live preview)")
    @PostMapping("/preview")
    @PreAuthorize("hasAnyAuthority('INVESTMENT:CREATE', 'INVESTMENT:EDIT')")
    PreviewResponse preview(@Valid @RequestBody TermsRequest terms) {
        return PreviewResponse.of(terms.amount(), investments.preview(terms.toTerms()));
    }

    @Operation(summary = "Investments in my scope, newest first; filter by status or investor")
    @GetMapping
    @PreAuthorize("hasAuthority('INVESTMENT:VIEW')")
    PageResponse<InvestmentListItem> list(@RequestParam(required = false) InvestmentStatus status,
            @RequestParam(required = false) UUID investorId,
            @ParameterObject @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
            Pageable pageable) {
        Page<Investment> page = investments.list(CurrentUser.require(), status, investorId, pageable);
        Map<UUID, InvestorRef> names = new HashMap<>();
        return PageResponse.of(page, i -> InvestmentListItem.of(i,
                names.computeIfAbsent(i.getInvestorId(), id -> investments.investor(id).orElse(null)),
                investments.securityCheque(i).orElse(null)));
    }

    @Operation(summary = "Create an investment as a draft (INVT-01)")
    @PostMapping
    @PreAuthorize("hasAuthority('INVESTMENT:CREATE')")
    ResponseEntity<InvestmentResponse> create(@Valid @RequestBody InvestmentRequest req) {
        Investment i = investments.create(CurrentUser.require(), req.investorId(), req.toDraft());
        return ResponseEntity.created(URI.create("/api/v1/investments/" + i.getId())).body(response(i));
    }

    @Operation(summary = "Investment note PDF for print, download and share (INVT-06, 07); digits ENGLISH or MARATHI")
    @GetMapping(path = "/{id}/note.pdf", produces = org.springframework.http.MediaType.APPLICATION_PDF_VALUE)
    @PreAuthorize("hasAuthority('INVESTMENT:VIEW')")
    org.springframework.http.ResponseEntity<byte[]> note(@PathVariable UUID id,
            @org.springframework.web.bind.annotation.RequestParam(defaultValue = "ENGLISH")
            in.bhairavi.app.investment.application.InvestmentNoteService.Digits digits,
            @org.springframework.web.bind.annotation.RequestParam(defaultValue = "false") boolean download) {
        var actor = CurrentUser.require();
        byte[] pdf = notes.pdf(actor, id, digits);
        String name = in.bhairavi.app.investment.application.InvestmentNoteService.fileName(investments.get(actor, id));
        return org.springframework.http.ResponseEntity.ok()
                .contentType(org.springframework.http.MediaType.APPLICATION_PDF)
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        (download ? "attachment" : "inline") + "; filename=\"" + name + "\"")
                .header(org.springframework.http.HttpHeaders.CACHE_CONTROL, "no-store")
                .body(pdf);
    }

    record RemakeRequest(@jakarta.validation.constraints.Size(max = 1000) String reason) {
    }

    @Operation(summary = "Saved copies of the note (version, date, SHA-256)")
    @GetMapping("/{id}/notes")
    @PreAuthorize("hasAuthority('INVESTMENT:VIEW')")
    java.util.List<in.bhairavi.app.investment.application.InvestmentNoteService.SavedNote> notes(@PathVariable UUID id) {
        return notes.saved(CurrentUser.require(), id);
    }

    @Operation(summary = "Correction after approval: make a new version of the note with a reason; old copies are kept")
    @PostMapping("/{id}/notes/remake")
    @PreAuthorize("hasAuthority('INVESTMENT:ACTIVATE')")
    java.util.List<in.bhairavi.app.investment.application.InvestmentNoteService.SavedNote> remakeNote(@PathVariable UUID id,
            @jakarta.validation.Valid @RequestBody RemakeRequest r) {
        return notes.remake(CurrentUser.require(), id, r.reason());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('INVESTMENT:VIEW')")
    InvestmentResponse get(@PathVariable UUID id) {
        return response(investments.get(CurrentUser.require(), id));
    }

    @Operation(summary = "Change a draft's terms")
    @PatchMapping("/{id}")
    @PreAuthorize("hasAuthority('INVESTMENT:EDIT')")
    InvestmentResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateInvestmentRequest req) {
        return response(investments.update(CurrentUser.require(), id, req.toDraft()));
    }

    @Operation(summary = "Send a draft to Admin / Super Admin for approval")
    @PostMapping("/{id}/submit")
    @PreAuthorize("hasAuthority('INVESTMENT:EDIT') or hasAuthority('INVESTMENT:CREATE')")
    InvestmentResponse submit(@PathVariable UUID id) {
        return response(investments.submit(CurrentUser.require(), id));
    }

    @Operation(summary = "Approve, or activate a draft directly; takes the Ref. No. (INVT-04)")
    @PostMapping("/{id}/activate")
    @PreAuthorize("hasAuthority('INVESTMENT:ACTIVATE')")
    InvestmentResponse activate(@PathVariable UUID id) {
        return response(investments.activate(CurrentUser.require(), id));
    }

    @Operation(summary = "Reject with a reason; the investment goes back to draft")
    @PostMapping("/{id}/reject")
    @PreAuthorize("hasAuthority('INVESTMENT:ACTIVATE')")
    InvestmentResponse reject(@PathVariable UUID id, @Valid @RequestBody ReasonRequest req) {
        return response(investments.reject(CurrentUser.require(), id, req.reason()));
    }

    @Operation(summary = "Change the calculated amount (per period, or fixed-term maturity) with a reason (INVT-03)")
    @PatchMapping("/{id}/payout-amount")
    @PreAuthorize("hasAuthority('INVESTMENT:OVERRIDE_RETURN')")
    InvestmentResponse overrideAmount(@PathVariable UUID id, @Valid @RequestBody OverrideRequest req) {
        return response(investments.overrideAmount(CurrentUser.require(), id, req.amount(), req.reason()));
    }

    private InvestmentResponse response(Investment i) {
        return InvestmentResponse.of(i, investments.investor(i.getInvestorId()).orElse(null), investments.scheduleOf(i),
                investments.securityCheque(i).orElse(null));
    }
}
