package in.bhairavi.app.task.application;

import java.time.Clock;

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** TASK-06: to-do colours and late alerts every 5 minutes (TRD 6.5). Locked so only one API instance runs it. */
@Component
class TaskJobs {

    private final TaskService tasks;
    private final Clock clock;

    TaskJobs(TaskService tasks, Clock clock) {
        this.tasks = tasks;
        this.clock = clock;
    }

    @Scheduled(cron = "0 */5 * * * *", zone = "Asia/Kolkata")
    @SchedulerLock(name = "task-colours", lockAtMostFor = "PT4M")
    void colours() {
        tasks.colours(clock.instant());
    }
}
