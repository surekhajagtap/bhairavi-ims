package in.bhairavi.app.identity.infra;

import java.security.SecureRandom;
import java.util.Base64;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** HS256 signing key from {@code JWT_SECRET} (base64, at least 32 bytes). */
final class JwtKeys {

    private static final Logger log = LoggerFactory.getLogger(JwtKeys.class);

    private JwtKeys() {
    }

    static SecretKey from(String base64Secret, boolean required) {
        if (base64Secret == null || base64Secret.isBlank()) {
            if (required) {
                throw new IllegalStateException("JWT_SECRET must be set (base64 of at least 32 random bytes)");
            }
            log.warn("JWT_SECRET is not set: using a random key. Tokens stop working when the API restarts.");
            byte[] random = new byte[48];
            new SecureRandom().nextBytes(random);
            return new SecretKeySpec(random, "HmacSHA256");
        }
        byte[] bytes = Base64.getDecoder().decode(base64Secret.trim());
        if (bytes.length < 32) {
            throw new IllegalStateException("JWT_SECRET must decode to at least 32 bytes");
        }
        return new SecretKeySpec(bytes, "HmacSHA256");
    }
}
