package in.bhairavi.app.tracking.application;

import java.time.LocalTime;

import in.bhairavi.app.shared.jobs.DailyRuns;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Location clean-up at night; "no location" alerts every 15 minutes. */
@Component
class TrackingJobs {

    private final TrackingService tracking;
    private final DailyRuns daily;

    TrackingJobs(TrackingService tracking, DailyRuns daily) {
        this.tracking = tracking;
        this.daily = daily;
    }

    @Scheduled(cron = "0 */15 * * * *", zone = "Asia/Kolkata")
    @SchedulerLock(name = "tracking-jobs", lockAtMostFor = "PT10M")
    void run() {
        tracking.gapAlerts();
        daily.runOnceAfter("tracking-purge", LocalTime.of(1, 30), d -> tracking.purge());
    }
}
