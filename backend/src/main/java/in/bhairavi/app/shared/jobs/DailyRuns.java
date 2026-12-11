package in.bhairavi.app.shared.jobs;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.function.Consumer;

import in.bhairavi.app.shared.time.BusinessTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Runs a job once per business date (IST), on the first check at or after a time of day that can change in Settings
 * (e.g. the morning alert time). Scheduled methods call {@link #runOnceAfter} every minute; if the server was down at
 * that time, the job runs as soon as it is back the same day. The day is marked done only after the job succeeded,
 * so a failed run is tried again on the next check.
 */
@Component
public class DailyRuns {

    private static final Logger log = LoggerFactory.getLogger(DailyRuns.class);

    private final JdbcClient jdbc;
    private final Clock clock;

    DailyRuns(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** @return true if the job ran now */
    public boolean runOnceAfter(String jobName, LocalTime at, Consumer<LocalDate> job) {
        ZonedDateTime now = ZonedDateTime.now(clock.withZone(BusinessTime.IST));
        LocalDate today = now.toLocalDate();
        if (now.toLocalTime().isBefore(at) || doneOn(jobName, today)) {
            return false;
        }
        job.accept(today);
        jdbc.sql("""
                INSERT INTO daily_job_run (job_name, run_date, done_at) VALUES (:job, :date, :at)
                ON CONFLICT (job_name, run_date) DO NOTHING
                """).param("job", jobName).param("date", today).param("at", java.sql.Timestamp.from(clock.instant()))
                .update();
        log.info("Daily job {} done for {}", jobName, today);
        return true;
    }

    public boolean doneOn(String jobName, LocalDate date) {
        return jdbc.sql("SELECT count(*) FROM daily_job_run WHERE job_name = :job AND run_date = :date")
                .param("job", jobName).param("date", date).query(Long.class).single() > 0;
    }
}
