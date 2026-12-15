package in.bhairavi.app.task.application;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;

import in.bhairavi.app.settings.OfficeSettings;
import in.bhairavi.app.settings.SettingsFacade;
import in.bhairavi.app.shared.time.BusinessTime;
import in.bhairavi.app.task.domain.Task;
import in.bhairavi.app.task.domain.WorkCalendar;
import org.springframework.stereotype.Component;

/** Builds the {@link WorkCalendar} from Settings (office hours, weekly off, holidays) and works out to-do times. */
@Component
public class OfficeCalendar {

    static final double AMBER_SHARE = 0.8; // TASK-06: amber at 80 % of the TAT

    private final SettingsFacade settings;
    private final TaskProperties props;

    OfficeCalendar(SettingsFacade settings, TaskProperties props) {
        this.settings = settings;
        this.props = props;
    }

    public WorkCalendar calendar() {
        OfficeSettings o = settings.office();
        boolean set = o.officeStart() != null && o.officeEnd() != null && o.officeEnd().isAfter(o.officeStart());
        return new WorkCalendar(set ? o.officeStart() : props.defaultOfficeStart(),
                set ? o.officeEnd() : props.defaultOfficeEnd(), o.weeklyOff(), settings::isHoliday);
    }

    /** TAT in working minutes from {@code start}. */
    public Task.Timing forTat(Instant start, int tatMin) {
        WorkCalendar cal = calendar();
        LocalDateTime s = ist(start);
        LocalDateTime due = cal.addWorkingMinutes(s, tatMin);
        LocalDateTime amber = cal.addWorkingMinutes(s, (long) Math.ceil(tatMin * AMBER_SHARE));
        return timing(cal, start, tatMin, amber, due);
    }

    /** A fixed due time; the TAT is the working minutes until then. */
    public Task.Timing until(Instant start, Instant dueAt) {
        WorkCalendar cal = calendar();
        LocalDateTime s = ist(start);
        LocalDateTime due = ist(dueAt);
        int tat = (int) cal.workingMinutesBetween(s, due);
        LocalDateTime amber = tat == 0 ? due : cal.addWorkingMinutes(s, (long) Math.ceil(tat * AMBER_SHARE));
        if (amber.isAfter(due)) {
            amber = due;
        }
        return timing(cal, start, tat, amber, due);
    }

    /** Office closing time of a business date, e.g. the end of a payout's due day. */
    public Instant closingTime(LocalDate date) {
        return calendar().closingTime(date).atZone(BusinessTime.IST).toInstant();
    }

    private Task.Timing timing(WorkCalendar cal, Instant start, int tat, LocalDateTime amber, LocalDateTime due) {
        LocalDateTime escalate = cal.addWorkingMinutes(due, props.escalateAfterMin());
        return new Task.Timing(start, tat, utc(amber), utc(due), utc(escalate));
    }

    static LocalDateTime ist(Instant t) {
        return LocalDateTime.ofInstant(t, BusinessTime.IST);
    }

    private static Instant utc(LocalDateTime t) {
        return t.atZone(BusinessTime.IST).toInstant();
    }
}
