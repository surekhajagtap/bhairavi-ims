package in.bhairavi.app.attendance.application;

import java.time.LocalTime;

import in.bhairavi.app.shared.jobs.DailyRuns;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** After midnight (IST): yesterday's missing check-ins on a working day become ABSENT (ATT-07). */
@Component
class AttendanceJobs {

    static final String ABSENT = "attendance-mark-absent";

    private final AttendanceReports reports;
    private final DailyRuns daily;

    AttendanceJobs(AttendanceReports reports, DailyRuns daily) {
        this.reports = reports;
        this.daily = daily;
    }

    @Scheduled(cron = "0 */10 * * * *", zone = "Asia/Kolkata")
    @SchedulerLock(name = "attendance-mark-absent", lockAtMostFor = "PT5M")
    void markAbsent() {
        daily.runOnceAfter(ABSENT, LocalTime.of(0, 20), today -> reports.markAbsent(today.minusDays(1)));
    }
}
