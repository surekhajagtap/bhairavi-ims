package in.bhairavi.app.task;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.Set;

import in.bhairavi.app.task.domain.WorkCalendar;
import org.junit.jupiter.api.Test;

/** TAT is counted in office working minutes, skipping the weekly off and holidays (TASK-05, TRD 6.5). Test-first. */
class WorkCalendarTest {

    // 8:00–19:00, Sunday off, 26 Jan 2027 (Tuesday) a holiday.
    private static final LocalDate REPUBLIC_DAY = LocalDate.of(2027, 1, 26);
    private final WorkCalendar cal = new WorkCalendar(LocalTime.of(8, 0), LocalTime.of(19, 0),
            EnumSet.of(DayOfWeek.SUNDAY), Set.of(REPUBLIC_DAY)::contains);

    private static LocalDateTime at(String s) {
        return LocalDateTime.parse(s);
    }

    /** PRD 6 acceptance: 4-hour TAT at 5:30 pm, office ends 7:00 pm → due 10:30 am next working day. */
    @Test
    void prdAcceptanceFourHoursAtHalfPastFive() {
        assertThat(cal.addWorkingMinutes(at("2027-01-04T17:30"), 240)).isEqualTo(at("2027-01-05T10:30"));
    }

    @Test
    void withinTheSameDay() {
        assertThat(cal.addWorkingMinutes(at("2027-01-04T10:00"), 120)).isEqualTo(at("2027-01-04T12:00"));
        assertThat(cal.addWorkingMinutes(at("2027-01-04T18:00"), 60)).isEqualTo(at("2027-01-04T19:00")); // ends at closing
    }

    @Test
    void beforeOfficeHoursStartsAtOpening() {
        assertThat(cal.addWorkingMinutes(at("2027-01-04T06:15"), 30)).isEqualTo(at("2027-01-04T08:30"));
    }

    @Test
    void afterOfficeHoursStartsNextWorkingDay() {
        assertThat(cal.addWorkingMinutes(at("2027-01-04T21:00"), 30)).isEqualTo(at("2027-01-05T08:30"));
    }

    @Test
    void skipsTheWeeklyOff() {
        // Saturday 9 Jan 18:00 + 3 h → 1 h on Saturday, Sunday off, 2 h on Monday.
        assertThat(cal.addWorkingMinutes(at("2027-01-09T18:00"), 180)).isEqualTo(at("2027-01-11T10:00"));
        // Assigned on Sunday: starts Monday morning.
        assertThat(cal.addWorkingMinutes(at("2027-01-10T11:00"), 60)).isEqualTo(at("2027-01-11T09:00"));
    }

    @Test
    void skipsHolidays() {
        assertThat(cal.addWorkingMinutes(at("2027-01-25T18:00"), 120)).isEqualTo(at("2027-01-27T09:00"));
    }

    @Test
    void spansSeveralDays() {
        // 8 h days of 11 h: Monday 8:00 + 25 h = Mon 11 h + Tue 11 h + Wed 3 h.
        assertThat(cal.addWorkingMinutes(at("2027-01-04T08:00"), 25 * 60)).isEqualTo(at("2027-01-06T11:00"));
    }

    @Test
    void zeroMinutesIsTheNextWorkingMoment() {
        assertThat(cal.addWorkingMinutes(at("2027-01-04T12:00"), 0)).isEqualTo(at("2027-01-04T12:00"));
        assertThat(cal.addWorkingMinutes(at("2027-01-10T12:00"), 0)).isEqualTo(at("2027-01-11T08:00"));
    }

    @Test
    void workingMinutesBetweenIsTheInverse() {
        assertThat(cal.workingMinutesBetween(at("2027-01-04T17:30"), at("2027-01-05T10:30"))).isEqualTo(240);
        assertThat(cal.workingMinutesBetween(at("2027-01-09T18:00"), at("2027-01-11T10:00"))).isEqualTo(180);
        assertThat(cal.workingMinutesBetween(at("2027-01-04T21:00"), at("2027-01-05T07:00"))).isZero();
        assertThat(cal.workingMinutesBetween(at("2027-01-05T10:00"), at("2027-01-04T10:00"))).isZero();
    }

    @Test
    void closingTimeOfADay() {
        assertThat(cal.closingTime(LocalDate.of(2027, 1, 4))).isEqualTo(at("2027-01-04T19:00"));
    }

    @Test
    void badSettingsAreRefused() {
        assertThatThrownBy(() -> new WorkCalendar(LocalTime.of(19, 0), LocalTime.of(8, 0), Set.of(), d -> false))
                .isInstanceOf(IllegalArgumentException.class);
        WorkCalendar never = new WorkCalendar(LocalTime.of(8, 0), LocalTime.of(19, 0), EnumSet.allOf(DayOfWeek.class), d -> false);
        assertThatThrownBy(() -> never.addWorkingMinutes(at("2027-01-04T10:00"), 60)).isInstanceOf(IllegalStateException.class);
    }
}
