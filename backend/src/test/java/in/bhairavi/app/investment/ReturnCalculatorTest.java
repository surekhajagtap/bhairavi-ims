package in.bhairavi.app.investment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.List;

import in.bhairavi.app.investment.domain.Frequency;
import in.bhairavi.app.investment.domain.InvestmentType;
import in.bhairavi.app.investment.domain.PeriodUnit;
import in.bhairavi.app.investment.domain.RateBasis;
import in.bhairavi.app.investment.domain.ReturnCalculator;
import in.bhairavi.app.investment.domain.ReturnCalculator.Calculation;
import in.bhairavi.app.investment.domain.ReturnCalculator.Row;
import in.bhairavi.app.investment.domain.ReturnCalculator.Terms;
import in.bhairavi.app.investment.domain.TenureType;
import org.junit.jupiter.api.Test;

/**
 * TRD 6.1 with the owner's first-payout rule (6–7 Dec 2026): payout day defaults to the investment date's day; the
 * first payout is on the payout day in the month one period later, full amount, no pro-rata; both are editable.
 * Fixtures: the client's two sample notes (PRD section 6, CLAUDE.md).
 */
class ReturnCalculatorTest {

    static final long LAKH = 100_000L * 100; // ₹1,00,000 in paise

    static Terms monthly(long amount, int rateBp, RateBasis basis, Frequency f, Integer payoutDay, LocalDate invest) {
        return new Terms(InvestmentType.MONTHLY, amount, rateBp, basis, f, null, null, payoutDay, invest, null,
                TenureType.OPEN, 30, null, null, null);
    }

    // ------------------------------------------------------------------------------------------ client samples

    @Test
    void sampleNoteTenLakhAtTwoPercentMonthlyPayoutDaySix() {
        Calculation c = ReturnCalculator.calculate(monthly(10 * LAKH, 200, RateBasis.PER_MONTH, Frequency.MONTHLY, 6,
                LocalDate.of(2025, 8, 27)));
        assertThat(c.payoutPerPeriod()).isEqualTo(2_000_000L); // ₹20,000
        assertThat(c.firstPayoutDate()).isEqualTo(LocalDate.of(2025, 9, 6));
        assertThat(c.schedule()).extracting(Row::dueDate).startsWith(
                LocalDate.of(2025, 9, 6), LocalDate.of(2025, 10, 6), LocalDate.of(2025, 11, 6));
        assertThat(c.schedule()).allSatisfy(r -> {
            assertThat(r.amount()).isEqualTo(2_000_000L);
            assertThat(r.dueDate().getDayOfMonth()).isEqualTo(6);
            assertThat(r.kind()).isEqualTo(Row.Kind.RETURN);
        });
        assertThat(c.schedule()).hasSize(12); // open tenure: next 12 months (TRD 6.1)
        assertThat(c.maturityDate()).isNull();
    }

    @Test
    void sampleNoteFiveLakhFixedFortyTwoMonthsDirectMaturityAmount() {
        Terms t = new Terms(InvestmentType.FIXED, 5 * LAKH, null, null, null, null, null, null,
                LocalDate.of(2025, 10, 6), null, TenureType.FIXED_MONTHS, null, 42, 10 * LAKH, null);
        Calculation c = ReturnCalculator.calculate(t);
        assertThat(c.maturityDate()).isEqualTo(LocalDate.of(2029, 4, 6));
        assertThat(c.maturityAmount()).isEqualTo(10 * LAKH);
        assertThat(c.payoutPerPeriod()).isNull();
        assertThat(c.schedule()).containsExactly(new Row(1, LocalDate.of(2029, 4, 6), 10 * LAKH, Row.Kind.MATURITY));
    }

    // ------------------------------------------------------------------------------------------ first payout rule

    @Test
    void payoutDayDefaultsToTheInvestmentDayAndFirstPayoutIsOnePeriodLater() {
        LocalDate aug27 = LocalDate.of(2025, 8, 27);
        Calculation monthly = ReturnCalculator.calculate(monthly(LAKH, 200, RateBasis.PER_MONTH, Frequency.MONTHLY, null, aug27));
        assertThat(monthly.payoutDay()).isEqualTo(27);
        assertThat(monthly.firstPayoutDate()).isEqualTo(LocalDate.of(2025, 9, 27));

        assertThat(ReturnCalculator.calculate(monthly(LAKH, 200, RateBasis.PER_MONTH, Frequency.QUARTERLY, null, aug27))
                .firstPayoutDate()).isEqualTo(LocalDate.of(2025, 11, 27));
        assertThat(ReturnCalculator.calculate(monthly(LAKH, 2400, RateBasis.PER_YEAR, Frequency.YEARLY, null, aug27))
                .firstPayoutDate()).isEqualTo(LocalDate.of(2026, 8, 27));
        assertThat(ReturnCalculator.calculate(monthly(LAKH, 2400, RateBasis.PER_YEAR, Frequency.TWO_YEARLY, null, aug27))
                .firstPayoutDate()).isEqualTo(LocalDate.of(2027, 8, 27));
    }

    @Test
    void payoutDayInTheSameMonthStillWaitsOnePeriod() {
        Calculation c = ReturnCalculator.calculate(monthly(LAKH, 200, RateBasis.PER_MONTH, Frequency.MONTHLY, 6,
                LocalDate.of(2025, 8, 3)));
        assertThat(c.firstPayoutDate()).isEqualTo(LocalDate.of(2025, 9, 6));
    }

    @Test
    void consultantCanChooseTheFirstPayoutDate() {
        Terms t = new Terms(InvestmentType.MONTHLY, LAKH, 200, RateBasis.PER_MONTH, Frequency.MONTHLY, null, null, 10,
                LocalDate.of(2025, 8, 27), LocalDate.of(2025, 10, 10), TenureType.OPEN, 30, null, null, null);
        Calculation c = ReturnCalculator.calculate(t);
        assertThat(c.schedule()).extracting(Row::dueDate)
                .startsWith(LocalDate.of(2025, 10, 10), LocalDate.of(2025, 11, 10), LocalDate.of(2025, 12, 10));
        assertThat(c.schedule().get(0).amount()).isEqualTo(200_000L); // full amount, no pro-rata
    }

    @Test
    void shortMonthsUseTheirLastDay() {
        Calculation c = ReturnCalculator.calculate(monthly(LAKH, 200, RateBasis.PER_MONTH, Frequency.MONTHLY, 31,
                LocalDate.of(2026, 1, 31)));
        assertThat(c.schedule()).extracting(Row::dueDate).startsWith(
                LocalDate.of(2026, 2, 28), LocalDate.of(2026, 3, 31), LocalDate.of(2026, 4, 30), LocalDate.of(2026, 5, 31));
        Calculation leap = ReturnCalculator.calculate(monthly(LAKH, 200, RateBasis.PER_MONTH, Frequency.MONTHLY, 30,
                LocalDate.of(2028, 1, 30)));
        assertThat(leap.firstPayoutDate()).isEqualTo(LocalDate.of(2028, 2, 29));
    }

    // ------------------------------------------------------------------------------------------ amounts

    @Test
    void periodAmountScalesWithFrequencyAndBasis() {
        LocalDate d = LocalDate.of(2026, 1, 1);
        // 2 % per month on ₹1,00,000
        assertThat(calc(LAKH, 200, RateBasis.PER_MONTH, Frequency.MONTHLY, d)).isEqualTo(200_000L);
        assertThat(calc(LAKH, 200, RateBasis.PER_MONTH, Frequency.QUARTERLY, d)).isEqualTo(600_000L);
        assertThat(calc(LAKH, 200, RateBasis.PER_MONTH, Frequency.YEARLY, d)).isEqualTo(2_400_000L);
        assertThat(calc(LAKH, 200, RateBasis.PER_MONTH, Frequency.TWO_YEARLY, d)).isEqualTo(4_800_000L);
        // 18 % per year on ₹1,00,000
        assertThat(calc(LAKH, 1800, RateBasis.PER_YEAR, Frequency.MONTHLY, d)).isEqualTo(150_000L);
        assertThat(calc(LAKH, 1800, RateBasis.PER_YEAR, Frequency.YEARLY, d)).isEqualTo(1_800_000L);
    }

    @Test
    void roundsHalfUpOnceToThePaisa() {
        // ₹1,00,001 × 1.5 % / 12 = ₹125.00125 → 12500.125 paise → 12500
        assertThat(calc(100_001L * 100, 150, RateBasis.PER_YEAR, Frequency.MONTHLY, LocalDate.of(2026, 1, 1)))
                .isEqualTo(12_500L);
        // ₹333 × 1.5 % = ₹4.995 → 499.5 paise → 500
        assertThat(calc(333L * 100, 150, RateBasis.PER_MONTH, Frequency.MONTHLY, LocalDate.of(2026, 1, 1))).isEqualTo(500L);
    }

    @Test
    void customEveryNMonthsAndNDays() {
        Terms months = new Terms(InvestmentType.MONTHLY, LAKH, 200, RateBasis.PER_MONTH, Frequency.CUSTOM, 2,
                PeriodUnit.MONTHS, null, LocalDate.of(2026, 1, 15), null, TenureType.OPEN, 30, null, null, null);
        Calculation m = ReturnCalculator.calculate(months);
        assertThat(m.payoutPerPeriod()).isEqualTo(400_000L);
        assertThat(m.schedule()).extracting(Row::dueDate)
                .startsWith(LocalDate.of(2026, 3, 15), LocalDate.of(2026, 5, 15));

        Terms days = new Terms(InvestmentType.MONTHLY, LAKH, 200, RateBasis.PER_MONTH, Frequency.CUSTOM, 45,
                PeriodUnit.DAYS, null, LocalDate.of(2026, 1, 15), null, TenureType.OPEN, 30, null, null, null);
        Calculation d = ReturnCalculator.calculate(days);
        assertThat(d.payoutPerPeriod()).isEqualTo(300_000L); // 2 % × 45/30
        assertThat(d.payoutDay()).isNull();
        assertThat(d.schedule()).extracting(Row::dueDate)
                .startsWith(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 4, 15));

        Terms yearDays = new Terms(InvestmentType.MONTHLY, LAKH, 3650, RateBasis.PER_YEAR, Frequency.CUSTOM, 10,
                PeriodUnit.DAYS, null, LocalDate.of(2026, 1, 15), null, TenureType.OPEN, 30, null, null, null);
        assertThat(ReturnCalculator.calculate(yearDays).payoutPerPeriod()).isEqualTo(100_000L); // 36.5 % × 10/365
    }

    @Test
    void monthlyReturnWithFixedTenurePaysUntilMaturityThenPrincipal() {
        Terms t = new Terms(InvestmentType.MONTHLY, LAKH, 200, RateBasis.PER_MONTH, Frequency.QUARTERLY, null, null, 10,
                LocalDate.of(2026, 1, 10), null, TenureType.FIXED_MONTHS, null, 12, null, null);
        Calculation c = ReturnCalculator.calculate(t);
        assertThat(c.maturityDate()).isEqualTo(LocalDate.of(2027, 1, 10));
        assertThat(c.maturityAmount()).isEqualTo(LAKH);
        List<Row> rows = c.schedule();
        assertThat(rows).extracting(Row::dueDate).containsExactly(LocalDate.of(2026, 4, 10), LocalDate.of(2026, 7, 10),
                LocalDate.of(2026, 10, 10), LocalDate.of(2027, 1, 10), LocalDate.of(2027, 1, 10));
        assertThat(rows.get(4).kind()).isEqualTo(Row.Kind.MATURITY);
        assertThat(rows.get(4).amount()).isEqualTo(LAKH);
        assertThat(rows).extracting(Row::seq).containsExactly(1, 2, 3, 4, 5);
    }

    @Test
    void fixedTermMaturityFromRateWhenNoAmountEntered() {
        Terms t = new Terms(InvestmentType.FIXED, 5 * LAKH, 1200, RateBasis.PER_YEAR, null, null, null, null,
                LocalDate.of(2026, 1, 31), null, TenureType.FIXED_MONTHS, null, 13, null, null);
        Calculation c = ReturnCalculator.calculate(t);
        assertThat(c.maturityDate()).isEqualTo(LocalDate.of(2027, 2, 28));
        assertThat(c.maturityAmount()).isEqualTo(5 * LAKH + 6_500_000L); // 12 % × 13/12 of ₹5,00,000 = ₹65,000
    }

    @Test
    void adminOverrideReplacesThePeriodAmount() {
        Terms t = new Terms(InvestmentType.MONTHLY, LAKH, 200, RateBasis.PER_MONTH, Frequency.MONTHLY, null, null, 5,
                LocalDate.of(2026, 1, 5), null, TenureType.OPEN, 30, null, null, 210_000L);
        Calculation c = ReturnCalculator.calculate(t);
        assertThat(c.calculatedPayout()).isEqualTo(200_000L);
        assertThat(c.payoutPerPeriod()).isEqualTo(210_000L);
        assertThat(c.schedule()).allSatisfy(r -> assertThat(r.amount()).isEqualTo(210_000L));
    }

    @Test
    void rejectsIncompleteTerms() {
        LocalDate d = LocalDate.of(2026, 1, 1);
        assertThatThrownBy(() -> ReturnCalculator.calculate(monthly(0, 200, RateBasis.PER_MONTH, Frequency.MONTHLY, 1, d)))
                .hasMessageContaining("amount");
        assertThatThrownBy(() -> ReturnCalculator.calculate(new Terms(InvestmentType.MONTHLY, LAKH, null, null,
                Frequency.MONTHLY, null, null, null, d, null, TenureType.OPEN, 30, null, null, null)))
                .hasMessageContaining("rate");
        assertThatThrownBy(() -> ReturnCalculator.calculate(monthly(LAKH, 200, RateBasis.PER_MONTH, Frequency.MONTHLY, 32, d)))
                .hasMessageContaining("payout day");
        assertThatThrownBy(() -> ReturnCalculator.calculate(new Terms(InvestmentType.MONTHLY, LAKH, 200,
                RateBasis.PER_MONTH, Frequency.MONTHLY, null, null, 1, d, LocalDate.of(2025, 12, 1), TenureType.OPEN,
                30, null, null, null))).hasMessageContaining("first payout");
        assertThatThrownBy(() -> ReturnCalculator.calculate(new Terms(InvestmentType.FIXED, LAKH, null, null, null,
                null, null, null, d, null, TenureType.FIXED_MONTHS, null, 12, null, null)))
                .hasMessageContaining("maturity amount or a rate");
    }

    private static long calc(long amount, int bp, RateBasis basis, Frequency f, LocalDate d) {
        return ReturnCalculator.calculate(monthly(amount, bp, basis, f, d.getDayOfMonth(), d)).payoutPerPeriod();
    }
}
