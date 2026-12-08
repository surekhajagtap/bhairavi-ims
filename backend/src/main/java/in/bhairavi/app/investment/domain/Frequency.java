package in.bhairavi.app.investment.domain;

/** Payout frequency (INVT-01); CUSTOM uses "every N days/months". */
public enum Frequency {
    MONTHLY(1), QUARTERLY(3), YEARLY(12), TWO_YEARLY(24), CUSTOM(0);

    private final int months;

    Frequency(int months) {
        this.months = months;
    }

    /** Months in one period; 0 for CUSTOM. */
    public int months() {
        return months;
    }
}
