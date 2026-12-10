package in.bhairavi.app.investment.domain;

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

import in.bhairavi.app.shared.money.Money;

/**
 * Return calculation and payout schedule (TRD 6.1). A pure function: no clock, no database.
 *
 * <ul>
 *   <li>Payout per period = principal × rate × period months ÷ basis months (custom N days: N/30 per month, N/365
 *       per year), rounded HALF_UP to paise once. Never accumulated.</li>
 *   <li>Payout day defaults to the investment date's day. The first payout defaults to the payout day in the month
 *       one period after the investment month: full amount, no pro-rata (owner, 6–7 Dec 2026). Both are editable.</li>
 *   <li>Later payouts fall every period on the payout day; a shorter month uses its last day (31 → 30 Apr).</li>
 *   <li>Open tenure: rows for the next 12 months. Fixed months: rows up to the maturity date plus a MATURITY row
 *       returning the principal. Fixed-term type: one MATURITY row (entered amount, or principal + simple interest).</li>
 * </ul>
 */
public final class ReturnCalculator {

    static final int OPEN_HORIZON_MONTHS = 12;
    private static final int MAX_ROWS = 600;

    /**
     * Investment terms. Nullable fields are optional where the type does not use them. {@code payoutOverride} is the
     * Admin's changed period amount (INVT-03); {@code maturityAmount} is the fixed-term amount entered directly.
     */
    public record Terms(InvestmentType type, long amount, Integer rateBp, RateBasis rateBasis, Frequency frequency,
            Integer customEvery, PeriodUnit customUnit, Integer payoutDay, LocalDate investDate,
            LocalDate firstPayoutDate, TenureType tenureType, Integer noticeDays, Integer tenureMonths,
            Long maturityAmount, Long payoutOverride) {
    }

    /** One scheduled payment. */
    public record Row(int seq, LocalDate dueDate, long amount, Kind kind) {
        public enum Kind { RETURN, MATURITY }
    }

    /**
     * Result. {@code calculatedPayout} is the formula's amount; {@code payoutPerPeriod} is what is paid (the override
     * when there is one). Both are null for the fixed-term type.
     */
    public record Calculation(Long calculatedPayout, Long payoutPerPeriod, Integer payoutDay, LocalDate firstPayoutDate,
            LocalDate maturityDate, long maturityAmount, Long calculatedMaturity, List<Row> schedule) {
    }

    /** Thrown for missing or impossible terms; the message names the field in plain words. */
    public static class InvalidTermsException extends IllegalArgumentException {
        InvalidTermsException(String message) {
            super(message);
        }
    }

    private ReturnCalculator() {
    }

    public static Calculation calculate(Terms t) {
        return calculate(t, null);
    }

    /**
     * Same, with open-tenure rows up to {@code openUntil} instead of the first 12 months (used by the nightly job that
     * keeps the next 12 months of payout rows, TRD 6.1). Fixed tenures always run to maturity.
     */
    public static Calculation calculate(Terms t, LocalDate openUntil) {
        require(t.type() != null, "Choose the investment type.");
        require(t.amount() > 0, "The amount must be more than zero.");
        require(t.investDate() != null, "Enter the investment date.");
        require(t.tenureType() != null, "Choose the tenure.");
        return t.type() == InvestmentType.FIXED ? fixedTerm(t) : monthlyReturn(t, openUntil);
    }

    // ------------------------------------------------------------------------------------------ fixed term

    private static Calculation fixedTerm(Terms t) {
        require(t.tenureType() == TenureType.FIXED_MONTHS, "A fixed-term investment needs a tenure in months.");
        int months = tenureMonths(t);
        LocalDate maturity = t.investDate().plusMonths(months);
        Long fromRate = null;
        if (t.rateBp() != null) {
            require(t.rateBp() > 0 && t.rateBasis() != null, "Enter the rate and whether it is per month or per year.");
            fromRate = t.amount() + scaled(t.amount(), t.rateBp(), BigDecimal.valueOf(months),
                    BigDecimal.valueOf(t.rateBasis().months()));
        }
        Long entered = t.maturityAmount();
        require(entered != null || fromRate != null, "Enter the maturity amount or a rate.");
        require(entered == null || entered >= t.amount(), "The maturity amount cannot be less than the amount invested.");
        long maturityAmount = entered != null ? entered : fromRate;
        return new Calculation(null, null, null, null, maturity, maturityAmount, fromRate,
                List.of(new Row(1, maturity, maturityAmount, Row.Kind.MATURITY)));
    }

    // ------------------------------------------------------------------------------------------ monthly return

    private static Calculation monthlyReturn(Terms t, LocalDate openUntil) {
        require(t.rateBp() != null && t.rateBp() > 0, "Enter the rate of return.");
        require(t.rateBasis() != null, "Choose whether the rate is per month or per year.");
        require(t.frequency() != null, "Choose how often returns are paid.");
        Period period = period(t);

        long calculated = period.days > 0
                ? scaled(t.amount(), t.rateBp(), BigDecimal.valueOf(period.days),
                        BigDecimal.valueOf(t.rateBasis() == RateBasis.PER_MONTH ? 30 : 365))
                : scaled(t.amount(), t.rateBp(), BigDecimal.valueOf(period.months), BigDecimal.valueOf(t.rateBasis().months()));
        if (t.payoutOverride() != null) {
            require(t.payoutOverride() > 0, "The changed payout amount must be more than zero.");
        }
        long pay = t.payoutOverride() != null ? t.payoutOverride() : calculated;

        Integer payoutDay = null;
        if (period.days == 0) {
            payoutDay = t.payoutDay() != null ? t.payoutDay() : t.investDate().getDayOfMonth();
            require(payoutDay >= 1 && payoutDay <= 31, "The payout day must be between 1 and 31.");
        }
        LocalDate first = t.firstPayoutDate() != null ? t.firstPayoutDate() : defaultFirst(t.investDate(), period, payoutDay);
        require(first.isAfter(t.investDate()), "The first payout date must be after the investment date.");

        LocalDate maturity = null;
        if (t.tenureType() == TenureType.FIXED_MONTHS) {
            maturity = t.investDate().plusMonths(tenureMonths(t));
            require(!first.isAfter(maturity), "The first payout date must be on or before the maturity date.");
        } else {
            require(t.noticeDays() == null || t.noticeDays() >= 0, "Notice days cannot be negative.");
        }
        LocalDate until = maturity != null ? maturity
                : openUntil != null ? openUntil : t.investDate().plusMonths(OPEN_HORIZON_MONTHS);

        List<Row> rows = new ArrayList<>();
        for (int k = 0; k < MAX_ROWS; k++) {
            LocalDate due = k == 0 ? first : next(first, period, payoutDay, k);
            if (due.isAfter(until) && !rows.isEmpty()) {
                break;
            }
            rows.add(new Row(k + 1, due, pay, Row.Kind.RETURN));
        }
        if (maturity != null) {
            rows.add(new Row(rows.size() + 1, maturity, t.amount(), Row.Kind.MATURITY));
        }
        return new Calculation(calculated, pay, payoutDay, first, maturity, t.amount(), null, List.copyOf(rows));
    }

    private record Period(int months, int days) {
    }

    private static Period period(Terms t) {
        if (t.frequency() != Frequency.CUSTOM) {
            return new Period(t.frequency().months(), 0);
        }
        require(t.customEvery() != null && t.customEvery() > 0 && t.customUnit() != null,
                "For a custom frequency, enter every how many days or months.");
        require(t.customEvery() <= (t.customUnit() == PeriodUnit.DAYS ? 3650 : 120), "The custom period is too long.");
        return t.customUnit() == PeriodUnit.DAYS ? new Period(0, t.customEvery()) : new Period(t.customEvery(), 0);
    }

    /** Payout day in the month one period after the investment month; custom days: investment date + N days. */
    private static LocalDate defaultFirst(LocalDate invest, Period p, Integer payoutDay) {
        return p.days > 0 ? invest.plusDays(p.days) : onDay(YearMonth.from(invest).plusMonths(p.months), payoutDay);
    }

    /** k-th later payout: k periods after the first payout's month, on the payout day. */
    private static LocalDate next(LocalDate first, Period p, Integer payoutDay, int k) {
        return p.days > 0 ? first.plusDays((long) p.days * k) : onDay(YearMonth.from(first).plusMonths((long) p.months * k), payoutDay);
    }

    private static LocalDate onDay(YearMonth month, int day) {
        return month.atDay(Math.min(day, month.lengthOfMonth()));
    }

    private static int tenureMonths(Terms t) {
        require(t.tenureMonths() != null && t.tenureMonths() > 0 && t.tenureMonths() <= 600,
                "Enter the tenure in months (1 to 600).");
        return t.tenureMonths();
    }

    /** {@code paise × rateBp / 10000 × numerator / denominator}, rounded HALF_UP once. */
    private static long scaled(long paise, int rateBp, BigDecimal numerator, BigDecimal denominator) {
        BigDecimal v = BigDecimal.valueOf(paise)
                .multiply(BigDecimal.valueOf(rateBp))
                .multiply(numerator)
                .divide(BigDecimal.valueOf(Money.BASIS_POINTS_PER_UNIT).multiply(denominator), MathContext.DECIMAL128);
        return Money.roundToPaise(v);
    }

    private static void require(boolean ok, String message) {
        if (!ok) {
            throw new InvalidTermsException(message);
        }
    }
}
