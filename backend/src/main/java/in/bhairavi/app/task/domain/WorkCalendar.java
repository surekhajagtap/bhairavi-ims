package in.bhairavi.app.task.domain;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Office working time for TAT (TASK-05, TRD 6.5): minutes count only inside office hours on working days (not the
 * weekly off, not holidays). All times are IST wall-clock times. Pure and side-effect free.
 */
public final class WorkCalendar {

    /** Never search further than this for a working day (all days off = a settings mistake). */
    private static final int MAX_DAYS = 400;

    private final LocalTime open;
    private final LocalTime close;
    private final Set<DayOfWeek> weeklyOff;
    private final Predicate<LocalDate> holiday;

    public WorkCalendar(LocalTime open, LocalTime close, Set<DayOfWeek> weeklyOff, Predicate<LocalDate> holiday) {
        if (open == null || close == null || !close.isAfter(open)) {
            throw new IllegalArgumentException("Office closing time must be after the opening time");
        }
        this.open = open;
        this.close = close;
        this.weeklyOff = weeklyOff == null ? Set.of() : Set.copyOf(weeklyOff);
        this.holiday = holiday == null ? d -> false : holiday;
    }

    public boolean isWorkingDay(LocalDate d) {
        return !weeklyOff.contains(d.getDayOfWeek()) && !holiday.test(d);
    }

    public LocalDateTime closingTime(LocalDate d) {
        return d.atTime(close);
    }

    /** The moment {@code minutes} working minutes after {@code start}. */
    public LocalDateTime addWorkingMinutes(LocalDateTime start, long minutes) {
        if (minutes < 0) {
            throw new IllegalArgumentException("minutes must not be negative");
        }
        LocalDateTime t = nextWorkingMoment(start);
        long left = minutes;
        for (int i = 0; i < MAX_DAYS; i++) {
            long available = Duration.between(t, t.toLocalDate().atTime(close)).toMinutes();
            if (left <= available) {
                return t.plusMinutes(left);
            }
            left -= available;
            t = nextWorkingMoment(t.toLocalDate().plusDays(1).atTime(open));
        }
        throw new IllegalStateException("No working days found – check office hours, weekly off and holidays");
    }

    /** Working minutes from {@code from} to {@code to} (0 if {@code to} is not later). */
    public long workingMinutesBetween(LocalDateTime from, LocalDateTime to) {
        if (!to.isAfter(from)) {
            return 0;
        }
        long total = 0;
        LocalDate day = from.toLocalDate();
        for (int i = 0; !day.isAfter(to.toLocalDate()); i++, day = day.plusDays(1)) {
            if (i > MAX_DAYS * 10) {
                throw new IllegalStateException("Range too long");
            }
            if (!isWorkingDay(day)) {
                continue;
            }
            LocalDateTime s = max(from, day.atTime(open));
            LocalDateTime e = min(to, day.atTime(close));
            if (e.isAfter(s)) {
                total += Duration.between(s, e).toMinutes();
            }
        }
        return total;
    }

    /** {@code t} if it is inside office hours on a working day, else the next opening time. */
    LocalDateTime nextWorkingMoment(LocalDateTime t) {
        LocalDateTime c = t;
        for (int i = 0; i < MAX_DAYS; i++) {
            LocalDate d = c.toLocalDate();
            if (isWorkingDay(d) && c.toLocalTime().isBefore(close)) {
                return c.toLocalTime().isBefore(open) ? d.atTime(open) : c;
            }
            c = d.plusDays(1).atTime(open);
        }
        throw new IllegalStateException("No working days found – check office hours, weekly off and holidays");
    }

    private static LocalDateTime max(LocalDateTime a, LocalDateTime b) {
        return a.isAfter(b) ? a : b;
    }

    private static LocalDateTime min(LocalDateTime a, LocalDateTime b) {
        return a.isBefore(b) ? a : b;
    }
}
