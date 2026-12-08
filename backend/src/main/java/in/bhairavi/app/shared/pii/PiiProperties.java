package in.bhairavi.app.shared.pii;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * PII protection settings (NFR-04, TRD section 3).
 *
 * @param encryptionKey base64 of exactly 32 random bytes ({@code PII_ENCRYPTION_KEY}); AES-256-GCM key. The
 *                      lookup-hash key is derived from it (ADR-003), so there is only one secret to manage.
 */
@ConfigurationProperties("bhairavi.pii")
public record PiiProperties(String encryptionKey) {
}
