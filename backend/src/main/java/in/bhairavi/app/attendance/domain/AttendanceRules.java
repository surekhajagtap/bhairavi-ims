package in.bhairavi.app.attendance.domain;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZonedDateTime;

import in.bhairavi.app.shared.time.BusinessTime;

/**
 * ATT-03: late when the server's time (IST) is after office start + grace minutes. A check-in in the last minute of
 * grace (e.g. 7:10:59 with 7:00 + 10) is still on time. Also hours worked and the Admin review flag (TRD 6.4).
 */
public record AttendanceRules(LocalTime officeStart, int graceMin) {

    static final double POOR_ACCURACY_M = 100;

    public boolean isLate(Instant at) {
        return minutesLate(at) > 0;
    }

    /** Whole minutes after the end of grace (0 when on time). */
    public long minutesLate(Instant at) {
        ZonedDateTime t = at.atZone(BusinessTime.IST);
        ZonedDateTime limit = t.toLocalDate().atTime(officeStart).plusMinutes(graceMin).atZone(BusinessTime.IST);
        long late = Duration.between(limit, t).toMinutes();
        return Math.max(0, late);
    }

    public static long workedMinutes(Instant in, Instant out) {
        return Math.max(0, Duration.between(in, out).toMinutes());
    }

    /** Why the record needs an Admin look, or null. */
    public static String flag(boolean mocked, Double accuracyM) {
        if (mocked) {
            return "Location may be fake (mock location app)";
        }
        if (accuracyM != null && accuracyM > POOR_ACCURACY_M) {
            return "Weak GPS (±" + Math.round(accuracyM) + " m)";
        }
        return null;
    }
}
