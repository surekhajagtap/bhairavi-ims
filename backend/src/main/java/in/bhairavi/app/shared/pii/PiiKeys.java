package in.bhairavi.app.shared.pii;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The two PII keys (ADR-003): the AES-256 encryption key from {@code PII_ENCRYPTION_KEY}, and an HMAC-SHA256
 * lookup key derived from it with a fixed label, so a leaked lookup hash says nothing about the encryption key.
 */
public final class PiiKeys {

    static final int AES_KEY_BYTES = 32;
    private static final byte[] LOOKUP_LABEL = "bhairavi/pii/lookup-hash/v1".getBytes(StandardCharsets.UTF_8);
    private static final Logger log = LoggerFactory.getLogger(PiiKeys.class);

    private final SecretKey encryptionKey;
    private final SecretKey lookupKey;

    private PiiKeys(byte[] aesKey) {
        this.encryptionKey = new SecretKeySpec(aesKey, "AES");
        this.lookupKey = new SecretKeySpec(hmac(aesKey, LOOKUP_LABEL), "HmacSHA256");
    }

    /**
     * Builds the keys from the configured base64 value. A missing key is fatal when {@code required} (prod);
     * otherwise a random key is used with a warning, and anything encrypted cannot be read after a restart.
     */
    public static PiiKeys from(String base64Key, boolean required) {
        if (base64Key == null || base64Key.isBlank()) {
            if (required) {
                throw new IllegalStateException("PII_ENCRYPTION_KEY must be set (base64 of 32 random bytes)");
            }
            log.warn("PII_ENCRYPTION_KEY is not set: using a random key. Encrypted Aadhaar/PAN/account numbers "
                    + "cannot be read after the API restarts. Set it in infra/.env (openssl rand -base64 32).");
            byte[] random = new byte[AES_KEY_BYTES];
            new SecureRandom().nextBytes(random);
            return new PiiKeys(random);
        }
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(base64Key.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("PII_ENCRYPTION_KEY is not valid base64");
        }
        if (bytes.length != AES_KEY_BYTES) {
            throw new IllegalStateException("PII_ENCRYPTION_KEY must decode to exactly 32 bytes (AES-256)");
        }
        return new PiiKeys(bytes);
    }

    SecretKey encryptionKey() {
        return encryptionKey;
    }

    SecretKey lookupKey() {
        return lookupKey;
    }

    static byte[] hmac(byte[] key, byte[] data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(data);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 unavailable", e);
        }
    }
}
