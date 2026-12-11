package in.bhairavi.app.investor;

import java.time.LocalDate;
import java.util.UUID;

/** Events other modules may listen to; the to-do module (Phase 3 step 5) makes automatic to-dos from them (TASK-08). */
public final class InvestorEvents {

    private InvestorEvents() {
    }

    public enum Occasion { BIRTHDAY, ANNIVERSARY }

    /** An investor's birthday or wedding anniversary is today. {@code key} is unique per (occasion, investor, date). */
    public record OccasionToday(String key, Occasion occasion, LocalDate onDate, UUID investorId, UUID createdBy) {
    }
}
