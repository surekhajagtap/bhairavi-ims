package in.bhairavi.app.shared.money;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class MoneyTest {

    @Test
    void convertsRupeesToPaiseExactly() {
        assertThat(Money.rupeesToPaise(new BigDecimal("1000000"))).isEqualTo(100_000_000L);
        assertThat(Money.rupeesToPaise(new BigDecimal("1250.50"))).isEqualTo(125_050L);
        assertThat(Money.rupeesToPaise(new BigDecimal("0.01"))).isEqualTo(1L);
    }

    @Test
    void rejectsFractionsOfAPaisa() {
        assertThatThrownBy(() -> Money.rupeesToPaise(new BigDecimal("10.005")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void paiseToRupeesKeepsTwoDecimals() {
        assertThat(Money.paiseToRupees(2_000_000L)).isEqualByComparingTo("20000.00");
        assertThat(Money.paiseToRupees(2_000_000L).scale()).isEqualTo(2);
    }

    @Test
    void appliesBasisPointRate_clientSampleNote() {
        // ₹10,00,000 at 2% per month → ₹20,000 (PRD section 6)
        assertThat(Money.applyRate(100_000_000L, 200)).isEqualTo(2_000_000L);
    }

    @Test
    void roundsHalfUpOnceToPaise() {
        assertThat(Money.applyRate(1L, 5_000)).isEqualTo(1L);   // 0.5 paise → 1
        assertThat(Money.applyRate(1L, 4_999)).isEqualTo(0L);   // 0.4999 paise → 0
        assertThat(Money.roundToPaise(new BigDecimal("2.5"))).isEqualTo(3L);
        assertThat(Money.roundToPaise(new BigDecimal("-2.5"))).isEqualTo(-3L);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "0          | ₹0.00",
        "5          | ₹0.05",
        "99999      | ₹999.99",
        "100000     | ₹1,000.00",
        "10000000   | ₹1,00,000.00",
        "100000000  | ₹10,00,000.00",
        "1234567890 | ₹1,23,45,678.90",
        "-2000000   | -₹20,000.00"
    })
    void formatsInIndianGrouping(long paise, String expected) {
        assertThat(Money.formatIndian(paise)).isEqualTo(expected);
    }
}
