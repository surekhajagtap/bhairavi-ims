package in.bhairavi.app.cheque.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import in.bhairavi.app.cheque.ChequeRef;
import in.bhairavi.app.cheque.application.ChequeService;
import in.bhairavi.app.cheque.domain.BankAccount;
import in.bhairavi.app.cheque.domain.ChequeBook;
import in.bhairavi.app.cheque.domain.ChequeLeaf;
import in.bhairavi.app.cheque.domain.LeafColour;
import in.bhairavi.app.cheque.domain.LeafStatus;
import in.bhairavi.app.cheque.domain.Purpose;
import in.bhairavi.app.shared.pii.PiiKind;
import io.swagger.v3.oas.annotations.media.Schema;

/** Amounts are paise. Null cheque / maturity dates mean BLANK. */
final class ChequeDtos {

    private ChequeDtos() {
    }

    record AccountRequest(@NotBlank @Size(max = 120) String bank, @Size(max = 120) String branch,
            @NotBlank String accountNo, @NotBlank String ifsc) {
    }

    record AccountUpdateRequest(@NotBlank @Size(max = 120) String bank, @Size(max = 120) String branch,
            @NotBlank String ifsc, boolean active) {
    }

    @Schema(description = "accountNo is masked unless the caller holds PII:VIEW")
    record AccountResponse(UUID id, String bank, String branch, String accountNo, String ifsc, boolean active,
            String label) {

        static AccountResponse of(BankAccount a, boolean pii) {
            return new AccountResponse(a.getId(), a.getBank(), a.getBranch(),
                    pii ? a.getAccountNo() : PiiKind.BANK_ACCOUNT.mask(a.getAccountNo()), a.getIfsc(), a.isActive(),
                    a.label());
        }
    }

    record BookRequest(@NotNull UUID bankAccountId, @NotBlank String firstNo, @NotBlank String lastNo) {
    }

    @Schema(description = "A cheque book with its leaf counts per status; lowLeaves = fewer than 5 unused (CHQ-08)")
    record BookResponse(UUID id, UUID bankAccountId, String bankLabel, String firstNo, String lastNo, String range,
            int leafCount, long available, Map<LeafStatus, Long> counts, boolean lowLeaves, Instant createdAt) {

        static BookResponse of(ChequeService.BookView v) {
            ChequeBook b = v.book();
            return new BookResponse(b.getId(), b.getBankAccountId(), v.account().label(), b.getFirstNo(),
                    b.getLastNo(), b.range(), b.getLeafCount(), v.available(), v.counts(), v.lowLeaves(),
                    b.getCreatedAt());
        }
    }

    record LeafResponse(UUID id, UUID bookId, String bookRange, String bankLabel, String chequeNo, LeafStatus status,
            Purpose purpose, String issuedTo, Long amount, LocalDate chequeDate, LocalDate maturityDate,
            UUID investmentId, String remark, LeafColour colour, Instant issuedAt, Long version) {

        static LeafResponse of(ChequeLeaf l, ChequeBook book, BankAccount account) {
            return new LeafResponse(l.getId(), l.getBookId(), book == null ? null : book.range(),
                    account == null ? null : account.label(), l.getChequeNo(), l.getStatus(), l.getPurpose(),
                    l.getIssuedTo(), l.getAmount(), l.getChequeDate(), l.getMaturityDate(), l.getInvestmentId(),
                    l.getRemark(), l.getColour(), l.getIssuedAt(), l.getVersion());
        }
    }

    @Schema(description = "Issue a leaf (CHQ-03). version = the version you saw; a changed leaf is refused.")
    record IssueRequest(@NotNull Purpose purpose, @NotBlank @Size(max = 200) String issuedTo, Long amount,
            LocalDate chequeDate, LocalDate maturityDate, @Size(max = 1000) String remark, Long version) {

        ChequeService.IssueCommand toCommand() {
            return new ChequeService.IssueCommand(purpose, issuedTo, amount, chequeDate, maturityDate, remark, version);
        }
    }

    record StatusRequest(@NotNull LeafStatus status, @Size(max = 1000) String remark, Long version) {
    }

    record ColourRequest(LeafColour colour) {
    }

    record AvailableCheque(UUID id, String chequeNo, UUID bankAccountId, String bankLabel) {

        static AvailableCheque of(ChequeRef r) {
            return new AvailableCheque(r.id(), r.chequeNo(), r.bankAccountId(), r.bankLabel());
        }
    }
}
