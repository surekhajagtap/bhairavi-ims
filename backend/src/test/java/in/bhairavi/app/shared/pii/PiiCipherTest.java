package in.bhairavi.app.shared.pii;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.security.SecureRandom;
import java.util.Base64;

import org.junit.jupiter.api.Test;

/** NFR-04: AES-256-GCM at rest; changed data or a wrong key fails loudly; the value never appears in errors. */
class PiiCipherTest {

    static String randomKey() {
        byte[] b = new byte[32];
        new SecureRandom().nextBytes(b);
        return Base64.getEncoder().encodeToString(b);
    }

    final PiiCipher cipher = new PiiCipher(PiiKeys.from(randomKey(), true));

    @Test
    void roundTripsUnicodeAndKeepsNull() {
        assertThat(cipher.decrypt(cipher.encrypt("123412348020"))).isEqualTo("123412348020");
        assertThat(cipher.decrypt(cipher.encrypt("खाते 00123"))).isEqualTo("खाते 00123");
        assertThat(cipher.encrypt(null)).isNull();
        assertThat(cipher.decrypt(null)).isNull();
    }

    @Test
    void storedFormHidesTheValueAndDiffersEachTime() {
        String a = cipher.encrypt("ABCDE1234F");
        String b = cipher.encrypt("ABCDE1234F");
        assertThat(a).startsWith("v1:").doesNotContain("ABCDE1234F").isNotEqualTo(b);
    }

    @Test
    void detectsTampering() {
        String stored = cipher.encrypt("123412348020");
        byte[] raw = Base64.getDecoder().decode(stored.substring(3));
        raw[raw.length - 1] ^= 1;
        String tampered = "v1:" + Base64.getEncoder().encodeToString(raw);
        assertThatThrownBy(() -> cipher.decrypt(tampered))
                .isInstanceOf(PiiCipher.PiiCryptoException.class)
                .hasMessageNotContaining("123412348020");
        assertThatThrownBy(() -> cipher.decrypt("v1:AAAA")).isInstanceOf(PiiCipher.PiiCryptoException.class);
        assertThatThrownBy(() -> cipher.decrypt("plain-text")).isInstanceOf(PiiCipher.PiiCryptoException.class);
    }

    @Test
    void wrongKeyCannotDecrypt() {
        String stored = cipher.encrypt("123412348020");
        PiiCipher other = new PiiCipher(PiiKeys.from(randomKey(), true));
        assertThatThrownBy(() -> other.decrypt(stored)).isInstanceOf(PiiCipher.PiiCryptoException.class);
    }

    @Test
    void keyIsRequiredInProdAndMustBe32Bytes() {
        assertThatThrownBy(() -> PiiKeys.from("", true)).hasMessageContaining("PII_ENCRYPTION_KEY must be set");
        assertThatThrownBy(() -> PiiKeys.from(null, true)).hasMessageContaining("PII_ENCRYPTION_KEY must be set");
        assertThatThrownBy(() -> PiiKeys.from(Base64.getEncoder().encodeToString(new byte[16]), true))
                .hasMessageContaining("exactly 32 bytes");
        assertThatThrownBy(() -> PiiKeys.from("not base64!", true)).hasMessageContaining("not valid base64");
    }

    @Test
    void devWithoutKeyUsesARandomKey() {
        PiiCipher dev = new PiiCipher(PiiKeys.from("", false));
        assertThat(dev.decrypt(dev.encrypt("x"))).isEqualTo("x");
    }

    @Test
    void converterEncryptsOnWriteAndDecryptsOnRead() {
        EncryptedStringConverter converter = new EncryptedStringConverter(cipher);
        String column = converter.convertToDatabaseColumn("00123456789");
        assertThat(column).startsWith("v1:");
        assertThat(converter.convertToEntityAttribute(column)).isEqualTo("00123456789");
        assertThat(converter.convertToDatabaseColumn(null)).isNull();
    }
}
