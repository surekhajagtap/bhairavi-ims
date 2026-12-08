package in.bhairavi.app.shared.words;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Amount in words, Indian system (lakh / crore), English and Marathi (INVT-06, PRD section 6 sample note). */
class AmountInWordsTest {

    @Test
    void prdSampleNote() {
        assertThat(AmountInWords.english(100_000_000L)).isEqualTo("Ten Lakh Rupees Only");
        assertThat(AmountInWords.marathi(100_000_000L)).isEqualTo("दहा लाख रुपये मात्र");
        assertThat(AmountInWords.marathi(2_000_000L)).isEqualTo("वीस हजार रुपये मात्र");
        assertThat(AmountInWords.english(2_000_000L)).isEqualTo("Twenty Thousand Rupees Only");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "0          | Zero Rupees Only",
        "1          | One Rupee Only",
        "15         | Fifteen Rupees Only",
        "101        | One Hundred One Rupees Only",
        "999        | Nine Hundred Ninety Nine Rupees Only",
        "1050       | One Thousand Fifty Rupees Only",
        "150000     | One Lakh Fifty Thousand Rupees Only",
        "1234567    | Twelve Lakh Thirty Four Thousand Five Hundred Sixty Seven Rupees Only",
        "10000000   | One Crore Rupees Only",
        "250000000  | Twenty Five Crore Rupees Only",
    })
    void englishUsesLakhAndCrore(long rupees, String words) {
        assertThat(AmountInWords.english(rupees * 100)).isEqualTo(words);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "1          | एक रुपया मात्र",
        "100        | शंभर रुपये मात्र",
        "150        | एकशे पन्नास रुपये मात्र",
        "275        | दोनशे पंच्याहत्तर रुपये मात्र",
        "1000       | एक हजार रुपये मात्र",
        "500000     | पाच लाख रुपये मात्र",
        "1000000    | दहा लाख रुपये मात्र",
        "1234567    | बारा लाख चौतीस हजार पाचशे सदुसष्ठ रुपये मात्र",
        "10000000   | एक कोटी रुपये मात्र",
    })
    void marathiUsesLakhAndCrore(long rupees, String words) {
        assertThat(AmountInWords.marathi(rupees * 100)).isEqualTo(words);
    }

    @Test
    void paiseAreAdded() {
        assertThat(AmountInWords.english(125_050L)).isEqualTo("One Thousand Two Hundred Fifty Rupees and Fifty Paise Only");
        assertThat(AmountInWords.marathi(125_050L)).isEqualTo("एक हजार दोनशे पन्नास रुपये आणि पन्नास पैसे मात्र");
    }

    @Test
    void everyMarathiNumberBelowHundredIsDistinct() {
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (int i = 1; i < 100; i++) {
            assertThat(seen.add(AmountInWords.marathiBelowHundred(i))).as("word for %d", i).isTrue();
        }
    }

    @Test
    void negativeAmountsAreRejected() {
        assertThatThrownBy(() -> AmountInWords.english(-1)).isInstanceOf(IllegalArgumentException.class);
    }
}
