package in.bhairavi.app.investment.domain;

/** Whether the rate is per month or per year (INVT-01). */
public enum RateBasis {
    PER_MONTH(1), PER_YEAR(12);

    private final int months;

    RateBasis(int months) {
        this.months = months;
    }

    /** Basis months of TRD 6.1: 1 per month, 12 per year. */
    public int months() {
        return months;
    }
}
