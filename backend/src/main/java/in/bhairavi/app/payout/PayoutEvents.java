package in.bhairavi.app.payout;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Events other modules may listen to. The to-do module (Phase 3 step 5) turns {@link ReminderRaised} into an
 * automatic to-do and closes it on {@link Paid} (TASK-08). Amounts are paise.
 */
public final class PayoutEvents {

    private PayoutEvents() {
    }

    /** Why a reminder went out. */
    public enum Reason { DUE_SOON, OVERDUE, MATURITY_SOON, MATURITY_TODAY }

    /**
     * A reminder for one payout on one business date. {@code payMode}: how the investor is paid (PHONEPE, UPI, …). {@code key} is unique per (reason, payout, date), so a listener
     * can ignore a repeat.
     */
    public record ReminderRaised(String key, Reason reason, LocalDate onDate, UUID payoutId, UUID investmentId,
            UUID investorId, UUID ownerId, String refNo, String kind, LocalDate dueDate, long amount, String payMode) {
    }

    /** A payout was marked paid. */
    public record Paid(UUID payoutId, UUID investmentId, UUID investorId, UUID ownerId, LocalDate paidOn,
            UUID paidBy) {
    }
}
