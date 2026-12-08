package in.bhairavi.app.shared.pii;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** INVR-05 masking and INVR-02 duplicate-lookup hashing. */
class PiiKindAndHasherTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "AADHAAR      | 1234 1234 8020   | XXXX XXXX 8020",
        "AADHAAR      | 123412348020     | XXXX XXXX 8020",
        "PAN          | abcde1234f       | XXXXXX234F",
        "BANK_ACCOUNT | 0012-3456 7890   | XXXXXXXX7890",
        "MOBILE       | +91 98000 00001  | XXXXXX0001",
    })
    void masksShowOnlyTheLastFour(PiiKind kind, String value, String masked) {
        assertThat(kind.mask(value)).isEqualTo(masked);
    }

    @Test
    void blankValuesStayEmpty() {
        assertThat(PiiKind.AADHAAR.mask(null)).isNull();
        assertThat(PiiKind.PAN.mask("  ")).isNull();
        assertThat(PiiKind.MOBILE.normalise("--")).isNull();
    }

    @Test
    void normalisesBeforeComparing() {
        assertThat(PiiKind.MOBILE.normalise("+91 98000-00001")).isEqualTo("9800000001");
        assertThat(PiiKind.MOBILE.normalise("09800000001")).isEqualTo("9800000001");
        assertThat(PiiKind.PAN.normalise(" abcde 1234f ")).isEqualTo("ABCDE1234F");
        assertThat(PiiKind.AADHAAR.normalise("1234-1234-8020")).isEqualTo("123412348020");
    }

    @Test
    void hashMatchesTheSameValueWrittenDifferently() {
        PiiHasher hasher = new PiiHasher(PiiKeys.from(PiiCipherTest.randomKey(), true));
        assertThat(hasher.hash(PiiKind.MOBILE, "+91 98000 00001")).isEqualTo(hasher.hash(PiiKind.MOBILE, "9800000001"))
                .hasSize(64);
        assertThat(hasher.hash(PiiKind.PAN, "abcde1234f")).isEqualTo(hasher.hash(PiiKind.PAN, "ABCDE1234F"));
        assertThat(hasher.hash(PiiKind.PAN, null)).isNull();
    }

    @Test
    void hashDependsOnKindAndKey() {
        String key = PiiCipherTest.randomKey();
        PiiHasher a = new PiiHasher(PiiKeys.from(key, true));
        PiiHasher sameKey = new PiiHasher(PiiKeys.from(key, true));
        PiiHasher otherKey = new PiiHasher(PiiKeys.from(PiiCipherTest.randomKey(), true));
        assertThat(a.hash(PiiKind.MOBILE, "9800000001")).isEqualTo(sameKey.hash(PiiKind.MOBILE, "9800000001"));
        assertThat(a.hash(PiiKind.MOBILE, "9800000001")).isNotEqualTo(otherKey.hash(PiiKind.MOBILE, "9800000001"));
        assertThat(a.hash(PiiKind.MOBILE, "1234567890")).isNotEqualTo(a.hash(PiiKind.AADHAAR, "1234567890"));
    }
}
