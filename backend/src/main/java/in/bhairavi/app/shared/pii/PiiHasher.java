package in.bhairavi.app.shared.pii;

import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

/**
 * Keyed lookup hash for duplicate checks on mobile and PAN (INVR-02, TRD section 3). HMAC-SHA256 instead of plain
 * SHA-256 (ADR-003): a 10-digit mobile or a PAN can be brute-forced from a plain hash in minutes, an HMAC cannot
 * without the key. The value is normalised first and the kind is part of the input, so the same text hashed as a
 * mobile and as a PAN never matches.
 */
public final class PiiHasher {

    private final PiiKeys keys;

    public PiiHasher(PiiKeys keys) {
        this.keys = keys;
    }

    /** 64-char lowercase hex; {@code null} or blank input gives {@code null}. */
    public String hash(PiiKind kind, String value) {
        String normal = kind.normalise(value);
        if (normal == null) {
            return null;
        }
        byte[] input = (kind.name() + ":" + normal).getBytes(StandardCharsets.UTF_8);
        return HexFormat.of().formatHex(PiiKeys.hmac(keys.lookupKey().getEncoded(), input));
    }
}
