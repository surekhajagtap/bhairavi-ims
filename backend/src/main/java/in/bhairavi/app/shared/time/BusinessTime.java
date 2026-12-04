package in.bhairavi.app.shared.time;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/**
 * Business dates are in India Standard Time; storage is UTC (TRD section 3, NFR-09).
 */
public final class BusinessTime {

    public static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    private BusinessTime() {
    }

    /** Today's business date in IST. */
    public static LocalDate today(Clock clock) {
        return LocalDate.now(clock.withZone(IST));
    }

    public static ZonedDateTime inIst(Instant instant) {
        return instant.atZone(IST);
    }
}
