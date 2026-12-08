package in.bhairavi.app.cheque.api;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.validation.Valid;

import in.bhairavi.app.audit.AuditFacade;
import in.bhairavi.app.cheque.api.ChequeDtos.AccountRequest;
import in.bhairavi.app.cheque.api.ChequeDtos.AccountResponse;
import in.bhairavi.app.cheque.api.ChequeDtos.AccountUpdateRequest;
import in.bhairavi.app.cheque.api.ChequeDtos.AvailableCheque;
import in.bhairavi.app.cheque.api.ChequeDtos.BookRequest;
import in.bhairavi.app.cheque.api.ChequeDtos.BookResponse;
import in.bhairavi.app.cheque.api.ChequeDtos.ColourRequest;
import in.bhairavi.app.cheque.api.ChequeDtos.IssueRequest;
import in.bhairavi.app.cheque.api.ChequeDtos.LeafResponse;
import in.bhairavi.app.cheque.api.ChequeDtos.StatusRequest;
import in.bhairavi.app.cheque.application.ChequeExcelExport;
import in.bhairavi.app.cheque.application.ChequeService;
import in.bhairavi.app.cheque.domain.BankAccount;
import in.bhairavi.app.cheque.domain.ChequeBook;
import in.bhairavi.app.cheque.domain.ChequeLeaf;
import in.bhairavi.app.cheque.domain.LeafStatus;
import in.bhairavi.app.shared.security.CurrentUser;
import in.bhairavi.app.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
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
@RequestMapping("/api/v1")
@Tag(name = "Cheques")
class ChequeController {

    static final MediaType XLSX = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final ChequeService cheques;
    private final ChequeExcelExport excel;
    private final AuditFacade audit;

    ChequeController(ChequeService cheques, ChequeExcelExport excel, AuditFacade audit) {
        this.cheques = cheques;
        this.excel = excel;
        this.audit = audit;
    }

    // ------------------------------------------------------------------------------------------ bank accounts

    @Operation(summary = "Bank accounts (CHQ-01); account numbers masked without PII:VIEW")
    @GetMapping("/bank-accounts")
    @PreAuthorize("hasAuthority('CHEQUE:VIEW')")
    List<AccountResponse> accounts() {
        boolean pii = CurrentUser.require().has("PII:VIEW");
        return cheques.accounts().stream().map(a -> AccountResponse.of(a, pii)).toList();
    }

    @PostMapping("/bank-accounts")
    @PreAuthorize("hasAuthority('CHEQUE:MANAGE')")
    ResponseEntity<AccountResponse> createAccount(@Valid @RequestBody AccountRequest req) {
        BankAccount a = cheques.createAccount(req.bank(), req.branch(), req.accountNo(), req.ifsc());
        return ResponseEntity.created(URI.create("/api/v1/bank-accounts/" + a.getId()))
                .body(AccountResponse.of(a, CurrentUser.require().has("PII:VIEW")));
    }

    @Operation(summary = "Change bank, branch, IFSC or mark inactive (the account number cannot change)")
    @PatchMapping("/bank-accounts/{id}")
    @PreAuthorize("hasAuthority('CHEQUE:MANAGE')")
    AccountResponse updateAccount(@PathVariable UUID id, @Valid @RequestBody AccountUpdateRequest req) {
        return AccountResponse.of(cheques.updateAccount(id, req.bank(), req.branch(), req.ifsc(), req.active()),
                CurrentUser.require().has("PII:VIEW"));
    }

    // ------------------------------------------------------------------------------------------ books

    @Operation(summary = "Cheque books with unused-leaf counts and the low-leaves warning (CHQ-02, CHQ-08)")
    @GetMapping("/cheque-books")
    @PreAuthorize("hasAuthority('CHEQUE:VIEW')")
    List<BookResponse> books(@RequestParam(required = false) UUID bankAccountId) {
        return cheques.books(bankAccountId).stream().map(BookResponse::of).toList();
    }

    @Operation(summary = "Add a cheque book from first to last number; one leaf per number (CHQ-02)")
    @PostMapping("/cheque-books")
    @PreAuthorize("hasAuthority('CHEQUE:MANAGE')")
    ResponseEntity<BookResponse> createBook(@Valid @RequestBody BookRequest req) {
        ChequeService.BookView v = cheques.createBook(req.bankAccountId(), req.firstNo(), req.lastNo());
        return ResponseEntity.created(URI.create("/api/v1/cheque-books/" + v.book().getId())).body(BookResponse.of(v));
    }

    // ------------------------------------------------------------------------------------------ leaves

    @Operation(summary = "Cheque leaves, by cheque number; filter by book, account, status or search issued-to / number")
    @GetMapping("/cheque-leaves")
    @PreAuthorize("hasAuthority('CHEQUE:VIEW')")
    PageResponse<LeafResponse> leaves(@RequestParam(required = false) UUID bookId,
            @RequestParam(required = false) UUID bankAccountId, @RequestParam(required = false) LeafStatus status,
            @RequestParam(required = false) String q,
            @ParameterObject @PageableDefault(size = 50, sort = "chequeNo", direction = Sort.Direction.ASC) Pageable pageable) {
        Map<UUID, ChequeBook> books = cheques.booksById();
        Map<UUID, BankAccount> accounts = cheques.accountsById();
        return PageResponse.of(cheques.leaves(bookId, bankAccountId, status, q, pageable), l -> leaf(l, books, accounts));
    }

    @Operation(summary = "Unused cheques that can be chosen as an investment's security cheque (INVT-05)")
    @GetMapping("/cheque-leaves/available")
    @PreAuthorize("hasAnyAuthority('CHEQUE:VIEW', 'INVESTMENT:CREATE', 'INVESTMENT:EDIT')")
    List<AvailableCheque> available() {
        return cheques.available().stream().map(AvailableCheque::of).toList();
    }

    @Operation(summary = "Issue a cheque (CHQ-03); a leaf can be issued only once (CHQ-04, 409 CHEQUE_ALREADY_ISSUED)")
    @PostMapping("/cheque-leaves/{id}/issue")
    @PreAuthorize("hasAuthority('CHEQUE:ISSUE')")
    LeafResponse issue(@PathVariable UUID id, @Valid @RequestBody IssueRequest req) {
        return leaf(cheques.issue(id, req.toCommand()));
    }

    @Operation(summary = "Change status with a remark: not present, cancelled, stop required, stopped (CHQ-05)")
    @PostMapping("/cheque-leaves/{id}/status")
    @PreAuthorize("hasAuthority('CHEQUE:EDIT')")
    LeafResponse status(@PathVariable UUID id, @Valid @RequestBody StatusRequest req) {
        return leaf(cheques.changeStatus(id, req.status(), req.remark(), req.version()));
    }

    @Operation(summary = "Set the row colour (green / red / none) used on screen and in Excel (CHQ-05)")
    @PostMapping("/cheque-leaves/{id}/colour")
    @PreAuthorize("hasAuthority('CHEQUE:EDIT')")
    LeafResponse colour(@PathVariable UUID id, @RequestBody ColourRequest req) {
        return leaf(cheques.colour(id, req.colour()));
    }

    @Operation(summary = "Excel register in the client's format (CHQ-07)")
    @GetMapping(value = "/cheque-leaves/export.xlsx", produces = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    @PreAuthorize("hasAuthority('CHEQUE:EXPORT')")
    ResponseEntity<byte[]> export(@RequestParam(required = false) UUID bankAccountId) {
        byte[] file = excel.export(bankAccountId);
        audit.record("EXPORT", "CHEQUE_REGISTER", bankAccountId, null,
                bankAccountId == null ? Map.of("scope", "all accounts") : Map.of("bankAccountId", bankAccountId));
        return ResponseEntity.ok()
                .contentType(XLSX)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename("cheque-register-" + LocalDate.now() + ".xlsx").build().toString())
                .body(file);
    }

    private LeafResponse leaf(ChequeLeaf l) {
        return leaf(l, cheques.booksById(), cheques.accountsById());
    }

    private static LeafResponse leaf(ChequeLeaf l, Map<UUID, ChequeBook> books, Map<UUID, BankAccount> accounts) {
        ChequeBook b = books.get(l.getBookId());
        return LeafResponse.of(l, b, b == null ? null : accounts.get(b.getBankAccountId()));
    }
}
