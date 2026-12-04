package in.bhairavi.app.shared.id;

import java.security.SecureRandom;
import java.time.Clock;
import java.util.UUID;

/**
 * Time-ordered UUID version 7 (RFC 9562): 48-bit Unix millisecond timestamp, version 7, 74 random bits.
 * Used for every primary key (TRD section 3).
 */
public final class UuidV7 {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static Clock clock = Clock.systemUTC();

    private UuidV7() {
    }

    public static UUID next() {
        return at(clock.millis());
    }

    static UUID at(long epochMillis) {
        long randA = RANDOM.nextInt(1 << 12);
        long randB = RANDOM.nextLong();
        long msb = ((epochMillis & 0xFFFF_FFFF_FFFFL) << 16) | (0x7L << 12) | randA;
        long lsb = (randB & 0x3FFF_FFFF_FFFF_FFFFL) | 0x8000_0000_0000_0000L;
        return new UUID(msb, lsb);
    }

    /** Unix epoch milliseconds encoded in a v7 UUID. */
    public static long timestampOf(UUID uuid) {
        if (uuid.version() != 7) {
            throw new IllegalArgumentException("Not a version 7 UUID: " + uuid);
        }
        return uuid.getMostSignificantBits() >>> 16;
    }
}
