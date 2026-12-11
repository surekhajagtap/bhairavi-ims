package in.bhairavi.app.payout.application;

import in.bhairavi.app.settings.SettingsFacade;
import in.bhairavi.app.shared.jobs.DailyRuns;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Payout housekeeping and reminders (IST). Locked so only one API instance runs them. */
@Component
class PayoutJobs {

    static final String MORNING = "payout-morning-reminders";

    private final PayoutService payouts;
    private final PayoutReminders reminders;
    private final SettingsFacade settings;
    private final DailyRuns daily;

    PayoutJobs(PayoutService payouts, PayoutReminders reminders, SettingsFacade settings, DailyRuns daily) {
        this.payouts = payouts;
        this.reminders = reminders;
        this.settings = settings;
        this.daily = daily;
    }

    /** Just after midnight: yesterday's unpaid payouts become overdue. */
    @Scheduled(cron = "0 5 0 * * *", zone = "Asia/Kolkata")
    @SchedulerLock(name = "payout-mark-overdue")
    void markOverdue() {
        payouts.markOverdue(payouts.today());
    }

    /**
     * Checked every minute: all payout reminders (due soon, not paid yesterday, investment ends) run once a day at
     * the Settings morning time, default 9:00 (PAY-04, 05; owner, 11 Dec 2026).
     */
    @Scheduled(cron = "0 * * * * *", zone = "Asia/Kolkata")
    @SchedulerLock(name = "payout-reminders", lockAtMostFor = "PT5M")
    void reminders() {
        daily.runOnceAfter(MORNING, settings.office().morningAlertTime(), reminders::morning);
    }
}
