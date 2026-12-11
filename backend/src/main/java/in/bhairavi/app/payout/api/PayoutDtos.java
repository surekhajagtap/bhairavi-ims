package in.bhairavi.app.payout.api;

import java.time.LocalDate;
import java.util.UUID;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import in.bhairavi.app.investor.InvestorRef;
import in.bhairavi.app.payout.domain.PaidMode;
import in.bhairavi.app.payout.domain.Payout;
import in.bhairavi.app.payout.domain.PayoutKind;
import in.bhairavi.app.payout.domain.PayoutStatus;
import io.swagger.v3.oas.annotations.media.Schema;

/** Amounts are paise. */
final class PayoutDtos {

    private PayoutDtos() {
    }

    record PaidRequest(@NotNull LocalDate paidOn, @NotNull PaidMode mode, @Size(max = 60) String ref,
            @Size(max = 1000) String remark) {
    }

    record InvestorSummary(UUID id, String customerNo, String nameEn, String nameMr) {

        static InvestorSummary of(InvestorRef r) {
            return r == null ? null : new InvestorSummary(r.id(), r.customerNo(), r.nameEn(), r.nameMr());
        }
    }

    @Schema(description = "status OVERDUE also for DUE rows already past their date (before the nightly job runs); "
            + "daysOverdue > 0 then")
    record PayoutResponse(UUID id, UUID investmentId, String refNo, InvestorSummary investor, int seqNo,
            LocalDate dueDate, long amount, PayoutKind kind, PayoutStatus status, long daysOverdue, LocalDate paidOn,
            PaidMode paidMode, String paidRef, String remark, String payMode) {

        static PayoutResponse of(Payout p, InvestorRef investor, LocalDate today) {
            boolean late = p.getStatus().unpaid() && p.getDueDate().isBefore(today);
            return new PayoutResponse(p.getId(), p.getInvestmentId(), p.getRefNo(), InvestorSummary.of(investor),
                    p.getSeqNo(), p.getDueDate(), p.getAmount(), p.getKind(),
                    late ? PayoutStatus.OVERDUE : p.getStatus(),
                    late ? java.time.temporal.ChronoUnit.DAYS.between(p.getDueDate(), today) : 0, p.getPaidOn(),
                    p.getPaidMode(), p.getPaidRef(), p.getRemark(), p.getPayMode());
        }
    }
}
