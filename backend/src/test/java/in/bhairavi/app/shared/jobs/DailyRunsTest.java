package in.bhairavi.app.shared.jobs;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import in.bhairavi.app.shared.time.BusinessTime;
import in.bhairavi.app.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

/** A daily job runs once per IST date, at the first check at or after its time (e.g. morning alert time 9:00). */
class DailyRunsTest extends IntegrationTest {

    @Autowired
    JdbcClient jdbc;

    @Test
    void runsOnceAtOrAfterTheTimeOfDay() {
        String job = "test-" + UUID.randomUUID();
        List<LocalDate> ran = new ArrayList<>();
        LocalTime nine = LocalTime.of(9, 0);

        assertThat(at("2027-01-04T08:59").runOnceAfter(job, nine, ran::add)).isFalse();
        assertThat(at("2027-01-04T09:00").runOnceAfter(job, nine, ran::add)).isTrue();
        assertThat(at("2027-01-04T09:01").runOnceAfter(job, nine, ran::add)).isFalse();
        assertThat(at("2027-01-04T18:30").runOnceAfter(job, nine, ran::add)).isFalse();
        // Server down at 9:00 the next day: it runs as soon as it checks again.
        assertThat(at("2027-01-05T11:42").runOnceAfter(job, nine, ran::add)).isTrue();
        assertThat(ran).containsExactly(LocalDate.of(2027, 1, 4), LocalDate.of(2027, 1, 5));
    }

    @Test
    void aFailedRunIsTriedAgain() {
        String job = "test-" + UUID.randomUUID();
        DailyRuns runs = at("2027-01-04T09:00");
        try {
            runs.runOnceAfter(job, LocalTime.of(9, 0), d -> {
                throw new IllegalStateException("mail server down");
            });
        } catch (IllegalStateException expected) {
            // the job's own error
        }
        assertThat(runs.doneOn(job, LocalDate.of(2027, 1, 4))).isFalse();
        assertThat(runs.runOnceAfter(job, LocalTime.of(9, 0), d -> { })).isTrue();
    }

    private DailyRuns at(String istDateTime) {
        ZonedDateTime t = java.time.LocalDateTime.parse(istDateTime).atZone(BusinessTime.IST);
        return new DailyRuns(jdbc, Clock.fixed(t.toInstant(), BusinessTime.IST));
    }
}
