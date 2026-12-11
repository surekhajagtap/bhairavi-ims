package in.bhairavi.app.investor.application;

import in.bhairavi.app.settings.SettingsFacade;
import in.bhairavi.app.shared.jobs.DailyRuns;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Checked every minute; birthday and anniversary reminders run once a day at the Settings morning time. */
@Component
class InvestorJobs {

    static final String MORNING = "investor-occasion-reminders";

    private final InvestorReminders reminders;
    private final SettingsFacade settings;
    private final DailyRuns daily;

    InvestorJobs(InvestorReminders reminders, SettingsFacade settings, DailyRuns daily) {
        this.reminders = reminders;
        this.settings = settings;
        this.daily = daily;
    }

    @Scheduled(cron = "0 * * * * *", zone = "Asia/Kolkata")
    @SchedulerLock(name = "investor-occasion-reminders", lockAtMostFor = "PT5M")
    void reminders() {
        daily.runOnceAfter(MORNING, settings.office().morningAlertTime(), reminders::morning);
    }
}
