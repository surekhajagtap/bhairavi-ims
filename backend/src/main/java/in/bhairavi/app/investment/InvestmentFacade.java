package in.bhairavi.app.investment;

import java.time.LocalDate;
import java.util.UUID;

import in.bhairavi.app.shared.security.AuthUser;

/** Public API of the investment module. */
public interface InvestmentFacade {

    /**
     * A running investment from the firm's paper records (Excel import). Text values: type MONTHLY / FIXED; modes CASH,
     * CHEQUE, UPI, NEFT, PHONEPE; rate basis PER_MONTH / PER_YEAR; frequency MONTHLY / QUARTERLY / YEARLY /
     * TWO_YEARLY. Amounts in paise, rate in basis points. {@code tenureMonths} null = no fixed end (notice days).
     * {@code paidUpTo}: returns due on or before this date were already paid before the app.
     */
    record ImportedInvestment(UUID investorId, String refNo, String type, LocalDate investDate, long amount, String mode,
            Integer rateBp, String rateBasis, String frequency, Integer payoutDay, LocalDate firstPayoutDate,
            Integer tenureMonths, Integer noticeDays, Long maturityAmount, String payoutMode, UUID securityChequeId,
            LocalDate paidUpTo) {
    }

    /** What an import created. */
    record Imported(UUID investmentId, int payouts, int markedPaid) {
    }

    /**
     * Import (Super Admin): saves the investment as ACTIVE with its existing paper Ref. No. (kept as it is; the series
     * continues after the highest), issues the security cheque and creates the payout rows – inside the caller's
     * transaction. Same calculation checks as the form. Refused if the Ref. No. is already in the app.
     */
    Imported importActive(AuthUser actor, ImportedInvestment in);
}
