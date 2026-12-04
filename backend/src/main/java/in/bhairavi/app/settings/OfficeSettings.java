package in.bhairavi.app.settings;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Set;

/**
 * Office location and hours (ATT-01) and alert timing (PAY-04, NTF-03). Times are IST wall-clock times.
 * Location and hours stay null until the Super Admin sets them.
 */
public record OfficeSettings(BigDecimal officeLat, BigDecimal officeLng, Integer radiusM, LocalTime officeStart,
        LocalTime officeEnd, Integer graceMin, Set<DayOfWeek> weeklyOff, int alertLeadDays,
        LocalTime morningAlertTime) {

    public boolean isConfigured() {
        return officeLat != null && officeLng != null && radiusM != null && officeStart != null && officeEnd != null
                && graceMin != null;
    }
}
