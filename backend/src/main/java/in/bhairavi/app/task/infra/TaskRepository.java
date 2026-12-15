package in.bhairavi.app.task.infra;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import in.bhairavi.app.task.domain.Task;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

public interface TaskRepository extends JpaRepository<Task, UUID>, JpaSpecificationExecutor<Task> {

    /** Open to-dos whose colour or escalation should change by {@code now}. */
    @Query("""
            select t from Task t where t.status in (in.bhairavi.app.task.domain.TaskStatus.TODO,
                                                    in.bhairavi.app.task.domain.TaskStatus.IN_PROGRESS)
              and ((t.slaState = in.bhairavi.app.task.domain.SlaState.GREEN and t.amberAt <= :now)
                or (t.slaState <> in.bhairavi.app.task.domain.SlaState.RED and t.dueAt <= :now)
                or (t.escalated = false and t.escalateAt <= :now))
            """)
    List<Task> findColourChanges(Instant now);

    Optional<Task> findByAutoKey(String autoKey);

    @Query("""
            select t from Task t where t.entityType = :entityType and t.entityId = :entityId
              and t.autoKey is not null and t.status <> in.bhairavi.app.task.domain.TaskStatus.CLOSED
            """)
    List<Task> findOpenAuto(String entityType, UUID entityId);

    /** Open outside-office to-dos of a person given before {@code before}, earliest due first. */
    @Query("""
            select t from Task t where t.assigneeId = :userId and t.outsideOffice = true
              and t.status in (in.bhairavi.app.task.domain.TaskStatus.TODO, in.bhairavi.app.task.domain.TaskStatus.IN_PROGRESS)
              and t.startedAt < :before
            order by t.dueAt
            """)
    List<Task> findOpenOutside(UUID userId, Instant before);
}
