package in.bhairavi.app.payout;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Public API of the payout module, used by investments (activation, override, nightly extension). */
public interface PayoutFacade {

    /** One scheduled payment; kind is RETURN or MATURITY. */
    record ScheduleRow(int seq, LocalDate dueDate, long amount, String kind) {
    }

    /**
     * Adds the rows that do not exist yet (by seq and kind), inside the caller's transaction. Existing rows – paid or
     * not – are never touched, so calling it again (nightly extension) is safe.
     */
    int addSchedule(UUID investmentId, UUID investorId, UUID ownerId, String refNo, String payMode,
            List<ScheduleRow> rows);

    /**
     * Import of running investments: unpaid rows due on or before {@code upTo} are marked paid on their due date,
     * with the given mode (PHONEPE, UPI, NEFT, CASH, CHEQUE) and the reference "Before the app". Returns how many.
     */
    int markPaidBefore(UUID investmentId, LocalDate upTo, String mode);

    /** Admin override (INVT-03): unpaid rows of this kind due on or after {@code from} get the new amount. */
    int changeUnpaidAmount(UUID investmentId, String kind, long amount, LocalDate from);
}
