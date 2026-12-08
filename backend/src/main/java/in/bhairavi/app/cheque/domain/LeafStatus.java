package in.bhairavi.app.cheque.domain;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * CHQ-05 statuses. ISSUED is reached only through the issue lock; RETURNED belongs to the R2 return flow (CHQ-06).
 * Manual changes allowed in R1 (each needs a remark): a missing leaf is marked NOT_PRESENT (and back to AVAILABLE if
 * found), an unused leaf can be CANCELLED, an issued cheque can be marked STOP_REQUIRED then STOPPED, or CANCELLED.
 */
public enum LeafStatus {
    AVAILABLE, ISSUED, STOP_REQUIRED, STOPPED, NOT_PRESENT, RETURNED, CANCELLED;

    private static final Map<LeafStatus, Set<LeafStatus>> MANUAL = Map.of(
            AVAILABLE, EnumSet.of(NOT_PRESENT, CANCELLED),
            NOT_PRESENT, EnumSet.of(AVAILABLE),
            ISSUED, EnumSet.of(STOP_REQUIRED, CANCELLED),
            STOP_REQUIRED, EnumSet.of(STOPPED, ISSUED));

    /** Statuses staff may set by hand from this one. */
    public Set<LeafStatus> manualNext() {
        return MANUAL.getOrDefault(this, EnumSet.noneOf(LeafStatus.class));
    }
}
