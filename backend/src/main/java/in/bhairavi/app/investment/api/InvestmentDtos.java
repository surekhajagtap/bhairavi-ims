package in.bhairavi.app.investment.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import in.bhairavi.app.cheque.ChequeRef;
import in.bhairavi.app.investment.domain.Frequency;
import in.bhairavi.app.investment.domain.Investment;
import in.bhairavi.app.investment.domain.InvestmentStatus;
import in.bhairavi.app.investment.domain.InvestmentType;
import in.bhairavi.app.investment.domain.PaymentMode;
import in.bhairavi.app.investment.domain.PeriodUnit;
import in.bhairavi.app.investment.domain.RateBasis;
import in.bhairavi.app.investment.domain.ReturnCalculator;
import in.bhairavi.app.investment.domain.ReturnCalculator.Calculation;
import in.bhairavi.app.investment.domain.TenureType;
import in.bhairavi.app.investor.InvestorRef;
import in.bhairavi.app.shared.words.AmountInWords;
import io.swagger.v3.oas.annotations.media.Schema;

/** Amounts are paise (₹10,00,000 = 100000000); rates are basis points (2 % = 200). */
final class InvestmentDtos {

    private InvestmentDtos() {
    }

    @Schema(description = "Investment terms. payoutDay and firstPayoutDate are optional: empty means the default "
            + "(investment date's day; same day one period later). maturityAmount: fixed term entered directly.")
    record TermsRequest(
            @NotNull InvestmentType type,
            @Positive long amount,
            Integer rateBp,
            RateBasis rateBasis,
            Frequency frequency,
            Integer customEvery,
            PeriodUnit customUnit,
            Integer payoutDay,
            @NotNull LocalDate investDate,
            LocalDate firstPayoutDate,
            @NotNull TenureType tenureType,
            Integer noticeDays,
            Integer tenureMonths,
            Long maturityAmount) {

        ReturnCalculator.Terms toTerms() {
            return new ReturnCalculator.Terms(type, amount, rateBp, rateBasis, frequency, customEvery, customUnit,
                    payoutDay, investDate, firstPayoutDate, tenureType, noticeDays, tenureMonths,
                    type == InvestmentType.FIXED ? maturityAmount : null, null);
        }
    }

    record InvestmentRequest(
            @NotNull UUID investorId,
            @NotNull TermsRequest terms,
            @NotNull PaymentMode mode,
            PaymentMode payoutMode,
            @Size(max = 2000) String remarks,
            UUID securityChequeId) {

        Investment.Draft toDraft() {
            return new Investment.Draft(terms.toTerms(), mode, payoutMode,
                    remarks == null || remarks.isBlank() ? null : remarks.strip(), securityChequeId);
        }
    }

    /** Edit of a draft: same as create without the investor (it cannot change). */
    record UpdateInvestmentRequest(
            @NotNull TermsRequest terms,
            @NotNull PaymentMode mode,
            PaymentMode payoutMode,
            @Size(max = 2000) String remarks,
            UUID securityChequeId) {

        Investment.Draft toDraft() {
            return new Investment.Draft(terms.toTerms(), mode, payoutMode,
                    remarks == null || remarks.isBlank() ? null : remarks.strip(), securityChequeId);
        }
    }

    record ReasonRequest(@Size(max = 1000) String reason) {
    }

    record OverrideRequest(@Positive long amount, @Size(max = 1000) String reason) {
    }

    record ScheduleRow(int seq, LocalDate dueDate, long amount, String kind) {

        static ScheduleRow of(ReturnCalculator.Row r) {
            return new ScheduleRow(r.seq(), r.dueDate(), r.amount(), r.kind().name());
        }
    }

    record Words(String en, String mr) {

        static Words of(Long paise) {
            return paise == null ? null : new Words(AmountInWords.english(paise), AmountInWords.marathi(paise));
        }
    }

    @Schema(description = "Calculation result (INVT-02). payoutPerPeriod is null for a fixed-term investment.")
    record PreviewResponse(Long calculatedPayout, Long payoutPerPeriod, Integer payoutDay, LocalDate firstPayoutDate,
            LocalDate maturityDate, long maturityAmount, Long calculatedMaturity, Words amountInWords,
            Words payoutInWords, Words maturityInWords, List<ScheduleRow> schedule) {

        static PreviewResponse of(long amount, Calculation c) {
            return new PreviewResponse(c.calculatedPayout(), c.payoutPerPeriod(), c.payoutDay(), c.firstPayoutDate(),
                    c.maturityDate(), c.maturityAmount(), c.calculatedMaturity(), Words.of(amount),
                    Words.of(c.payoutPerPeriod()), c.maturityDate() == null ? null : Words.of(c.maturityAmount()),
                    c.schedule().stream().map(ScheduleRow::of).toList());
        }
    }

    record InvestorSummary(UUID id, String customerNo, String nameEn, String nameMr) {

        static InvestorSummary of(InvestorRef r) {
            return r == null ? null : new InvestorSummary(r.id(), r.customerNo(), r.nameEn(), r.nameMr());
        }
    }

    record InvestmentResponse(UUID id, String refNo, InvestorSummary investor, InvestmentStatus status,
            InvestmentType type, LocalDate investDate, long amount, PaymentMode mode, Integer rateBp,
            RateBasis rateBasis, Frequency frequency, Integer customEvery, PeriodUnit customUnit, Integer payoutDay,
            LocalDate firstPayoutDate, PaymentMode payoutMode, Long payoutAmount, Long payoutAmountCalculated,
            String overrideReason, TenureType tenureType, Integer noticeDays, Integer tenureMonths,
            LocalDate maturityDate, Long maturityAmount, UUID securityChequeId, String remarks,
            Instant submittedAt, UUID decidedBy, Instant decidedAt, String rejectionReason, Instant activatedAt,
            UUID createdBy, Instant createdAt, PreviewResponse calculation, SecurityCheque securityCheque) {

        static InvestmentResponse of(Investment i, InvestorRef investor, Calculation c, ChequeRef cheque) {
            return new InvestmentResponse(i.getId(), i.getRefNo(), InvestorSummary.of(investor), i.getStatus(),
                    i.getType(), i.getInvestDate(), i.getAmount(), i.getMode(), i.getRateBp(), i.getRateBasis(),
                    i.getFrequency(), i.getCustomEvery(), i.getCustomUnit(), i.getPayoutDay(), i.getFirstPayoutDate(),
                    i.getPayoutMode(), i.getPayoutAmount(), i.getPayoutAmountCalculated(), i.getOverrideReason(),
                    i.getTenureType(), i.getNoticeDays(), i.getTenureMonths(), i.getMaturityDate(),
                    i.getMaturityAmount(), i.getSecurityChequeId(), i.getRemarks(), i.getSubmittedAt(),
                    i.getDecidedBy(), i.getDecidedAt(), i.getRejectionReason(), i.getActivatedAt(), i.getCreatedBy(),
                    i.getCreatedAt(), PreviewResponse.of(i.getAmount(), c), SecurityCheque.of(cheque));
        }
    }

    record SecurityCheque(UUID id, String chequeNo, String status, String bankLabel) {

        static SecurityCheque of(ChequeRef r) {
            return r == null ? null : new SecurityCheque(r.id(), r.chequeNo(), r.status(), r.bankLabel());
        }
    }

    record InvestmentListItem(UUID id, String refNo, InvestorSummary investor, InvestmentStatus status,
            InvestmentType type, LocalDate investDate, long amount, Long payoutAmount, Frequency frequency,
            LocalDate maturityDate, Long maturityAmount, Instant createdAt, SecurityCheque securityCheque) {

        static InvestmentListItem of(Investment i, InvestorRef investor, ChequeRef cheque) {
            return new InvestmentListItem(i.getId(), i.getRefNo(), InvestorSummary.of(investor), i.getStatus(),
                    i.getType(), i.getInvestDate(), i.getAmount(), i.getPayoutAmount(), i.getFrequency(),
                    i.getMaturityDate(), i.getMaturityAmount(), i.getCreatedAt(), SecurityCheque.of(cheque));
        }
    }
}
