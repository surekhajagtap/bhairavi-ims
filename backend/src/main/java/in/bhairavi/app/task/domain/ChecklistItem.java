package in.bhairavi.app.task.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import in.bhairavi.app.shared.id.UuidV7;

/** One tick-box line of a to-do (TASK-01). */
@Entity
@Table(name = "task_checklist_item")
public class ChecklistItem {

    @Id
    private UUID id = UuidV7.next();

    @Column(name = "task_id", nullable = false, updatable = false)
    private UUID taskId;

    @Column(nullable = false)
    private int position;

    @Column(nullable = false)
    private String text;

    @Column(nullable = false)
    private boolean done;

    @Column(name = "done_at")
    private Instant doneAt;

    @Column(name = "done_by")
    private UUID doneBy;

    protected ChecklistItem() {
    }

    public ChecklistItem(UUID taskId, int position, String text) {
        this.taskId = taskId;
        this.position = position;
        this.text = text;
    }

    public void tick(boolean done, UUID by, Instant at) {
        this.done = done;
        this.doneBy = done ? by : null;
        this.doneAt = done ? at : null;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTaskId() {
        return taskId;
    }

    public int getPosition() {
        return position;
    }

    public String getText() {
        return text;
    }

    public boolean isDone() {
        return done;
    }
}
