package in.bhairavi.app.shared.numbering;

import java.time.LocalDate;

/**
 * Human number series (TRD 6.2). MOIN/FTIN restart every calendar year (INVT-04); the year is that of the
 * activation date (owner decision, 6 Dec 2026). CUST never restarts. Quotation, invoice and credit-note series
 * (financial year) are added with the billing module in R3.
 */
public enum SequenceKey {

    /** Monthly-return investment: {@code MOIN027/2026}. */
    MOIN,
    /** Fixed-term investment: {@code FTIN001/2026}. */
    FTIN,
    /** Investor customer number: {@code C0001}, one series for all time (working default, awaiting owner OK). */
    CUST {
        @Override
        public String period(LocalDate businessDate) {
            return ALL_TIME;
        }

        @Override
        public String format(long value, String period) {
            return "C%04d".formatted(value);
        }
    };

    /** Period value of series that never restart. */
    public static final String ALL_TIME = "ALL";

    /** Period the number belongs to, from the business date (IST): the calendar year, e.g. {@code 2026}. */
    public String period(LocalDate businessDate) {
        return Integer.toString(businessDate.getYear());
    }

    /** Display form: prefix, at least three digits, slash, period. 1000 and above simply get more digits. */
    public String format(long value, String period) {
        return "%s%03d/%s".formatted(name(), value, period);
    }
}
