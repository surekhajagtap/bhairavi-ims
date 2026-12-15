package in.bhairavi.app.shared.words;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** INVT-06 "Marathi or English digits": ०–९ in Marathi text (CLAUDE.md: test-first). */
class MarathiDigitsTest {

    @Test
    void convertsEveryDigitAndLeavesTheRest() {
        assertThat(MarathiDigits.of("0123456789")).isEqualTo("०१२३४५६७८९");
        assertThat(MarathiDigits.of("दिनांक 06/04/2029 रोजी 1000000/-")).isEqualTo("दिनांक ०६/०४/२०२९ रोजी १००००००/-");
        assertThat(MarathiDigits.of("MOIN011/2025")).isEqualTo("MOIN०११/२०२५");
        assertThat(MarathiDigits.of("")).isEmpty();
        assertThat(MarathiDigits.of(null)).isNull();
    }

    @Test
    void sampleChequeNumber() {
        assertThat(MarathiDigits.of("009661")).isEqualTo("००९६६१");
    }

    @Test
    void backToEnglish() {
        assertThat(MarathiDigits.toEnglish("००९६६१ आणि 12")).isEqualTo("009661 आणि 12");
    }
}
