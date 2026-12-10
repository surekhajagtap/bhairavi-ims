package in.bhairavi.app.payout.domain;

/** PAY-01. OVERDUE is set by the nightly job for unpaid rows past their due date. SKIPPED is for R2 corrections. */
public enum PayoutStatus {
    DUE, PAID, OVERDUE, SKIPPED;

    public boolean unpaid() {
        return this == DUE || this == OVERDUE;
    }
}
