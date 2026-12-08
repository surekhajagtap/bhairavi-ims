package in.bhairavi.app.shared.pii;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;

/**
 * AES-256-GCM encryption of PII at rest (NFR-04). Stored form: {@code v1:} + base64(12-byte random IV ‖ ciphertext
 * ‖ 16-byte tag). The version prefix leaves room for key rotation. A changed or truncated value fails to decrypt
 * instead of returning wrong data. Values and keys are never logged.
 */
public final class PiiCipher {

    static final String PREFIX = "v1:";
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final PiiKeys keys;
    private final SecureRandom random = new SecureRandom();

    public PiiCipher(PiiKeys keys) {
        this.keys = keys;
    }

    /** Encrypts a value; {@code null} stays {@code null}. A fresh IV makes equal inputs encrypt differently. */
    public String encrypt(String plain) {
        if (plain == null) {
            return null;
        }
        try {
            byte[] iv = new byte[IV_BYTES];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, keys.encryptionKey(), new GCMParameterSpec(TAG_BITS, iv));
            byte[] sealed = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            byte[] out = ByteBuffer.allocate(iv.length + sealed.length).put(iv).put(sealed).array();
            return PREFIX + Base64.getEncoder().encodeToString(out);
        } catch (GeneralSecurityException e) {
            throw new PiiCryptoException("Could not encrypt a protected value", e);
        }
    }

    /** Decrypts a stored value; {@code null} stays {@code null}. Throws if the value was changed or the key is wrong. */
    public String decrypt(String stored) {
        if (stored == null) {
            return null;
        }
        if (!stored.startsWith(PREFIX)) {
            throw new PiiCryptoException("Protected value has an unknown format", null);
        }
        try {
            byte[] in = Base64.getDecoder().decode(stored.substring(PREFIX.length()));
            if (in.length <= IV_BYTES) {
                throw new PiiCryptoException("Protected value is truncated", null);
            }
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, keys.encryptionKey(), new GCMParameterSpec(TAG_BITS, in, 0, IV_BYTES));
            byte[] plain = cipher.doFinal(in, IV_BYTES, in.length - IV_BYTES);
            return new String(plain, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new PiiCryptoException("Could not decrypt a protected value (changed data or wrong key)", e);
        }
    }

    /** Thrown when encryption or decryption fails. The message never contains the value. */
    public static class PiiCryptoException extends RuntimeException {
        PiiCryptoException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
