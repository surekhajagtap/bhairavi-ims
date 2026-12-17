package in.bhairavi.app.task.domain;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import in.bhairavi.app.shared.audit.AuditedEntity;

/** One to-do for one person (TASK-01). Status and colour changes are in the activity log. */
@Entity
@Table(name = "task")
public class Task extends AuditedEntity {

    /** When the to-do is due: worked out from TAT in office minutes (or given directly). */
    public record Timing(Instant startedAt, int tatMin, Instant amberAt, Instant dueAt, Instant escalateAt) {
    }

    @Column(name = "group_id", nullable = false, updatable = false)
    private UUID groupId;

    @Column(nullable = false)
    private String title;

    private String details;

    @Column(name = "type_id")
    private UUID typeId;

    @Column(name = "assignee_id", nullable = false, updatable = false)
    private UUID assigneeId;

    @Column(name = "assigner_id", updatable = false)
    private UUID assignerId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TaskPriority priority = TaskPriority.NORMAL;

    @Column(name = "outside_office", nullable = false)
    private boolean outsideOffice;

    /** Where an outside-office to-do is (as typed), and its map position if given (ADR-005). */
    @Column(name = "place_text")
    private String placeText;

    @Column(name = "place_lat")
    private java.math.BigDecimal placeLat;

    @Column(name = "place_lng")
    private java.math.BigDecimal placeLng;

    @Column(name = "entity_type", updatable = false)
    private String entityType;

    @Column(name = "entity_id", updatable = false)
    private UUID entityId;

    @Column(name = "auto_key", updatable = false)
    private String autoKey;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(name = "tat_min", nullable = false)
    private int tatMin;

    @Column(name = "amber_at", nullable = false)
    private Instant amberAt;

    @Column(name = "due_at", nullable = false)
    private Instant dueAt;

    @Column(name = "escalate_at", nullable = false)
    private Instant escalateAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TaskStatus status = TaskStatus.TODO;

    @Enumerated(EnumType.STRING)
    @Column(name = "sla_state", nullable = false)
    private SlaState slaState = SlaState.GREEN;

    @Column(nullable = false)
    private boolean escalated;

    @Column(name = "done_at")
    private Instant doneAt;

    @Column(name = "done_remark")
    private String doneRemark;

    @Column(name = "cant_do_reason")
    private String cantDoReason;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Column(name = "closed_by")
    private UUID closedBy;

    @Column(name = "reopen_count", nullable = false)
    private int reopenCount;

    protected Task() {
    }

    public Task(UUID groupId, String title, String details, UUID typeId, UUID assigneeId, UUID assignerId,
            TaskPriority priority, boolean outsideOffice, String entityType, UUID entityId, String autoKey, Timing t) {
        this.groupId = groupId;
        this.title = title;
        this.details = details;
        this.typeId = typeId;
        this.assigneeId = assigneeId;
        this.assignerId = assignerId;
        this.priority = priority == null ? TaskPriority.NORMAL : priority;
        this.outsideOffice = outsideOffice;
        this.entityType = entityType;
        this.entityId = entityId;
        this.autoKey = autoKey;
        time(t);
    }

    private void time(Timing t) {
        this.startedAt = t.startedAt();
        this.tatMin = t.tatMin();
        this.amberAt = t.amberAt();
        this.dueAt = t.dueAt();
        this.escalateAt = t.escalateAt();
    }

    /** Given to oneself or made by the app: no one else needs to check it. */
    public boolean selfCheck() {
        return assignerId == null || assignerId.equals(assigneeId);
    }

    public void place(String text, java.math.BigDecimal lat, java.math.BigDecimal lng) {
        this.placeText = text;
        this.placeLat = lat;
        this.placeLng = lng;
    }

    public String getPlaceText() {
        return placeText;
    }

    public java.math.BigDecimal getPlaceLat() {
        return placeLat;
    }

    public java.math.BigDecimal getPlaceLng() {
        return placeLng;
    }

    public void start() {
        this.status = TaskStatus.IN_PROGRESS;
    }

    public void done(String remark, Instant at, UUID by) {
        this.doneAt = at;
        this.doneRemark = remark;
        this.cantDoReason = null;
        if (selfCheck()) {
            close(at, by);
        } else {
            this.status = TaskStatus.DONE;
        }
    }

    public void cantDo(String reason, Instant at) {
        this.cantDoReason = reason;
        this.doneAt = at;
        this.status = TaskStatus.CANT_DO;
    }

    public void close(Instant at, UUID by) {
        this.status = TaskStatus.CLOSED;
        this.closedAt = at;
        this.closedBy = by;
    }

    /** Back to the person with a fresh TAT from now; the reason is added to the details. */
    public void reopen(String reason, Timing t) {
        this.status = TaskStatus.TODO;
        this.slaState = SlaState.GREEN;
        this.escalated = false;
        this.reopenCount++;
        this.doneAt = null;
        this.closedAt = null;
        this.closedBy = null;
        this.details = (details == null || details.isBlank() ? "" : details + "\n\n") + "Reopened: " + reason;
        time(t);
    }

    public void colour(SlaState state) {
        this.slaState = state;
    }

    public void markEscalated() {
        this.escalated = true;
    }

    @Override
    public String auditEntityType() {
        return "TASK";
    }

    @Override
    public Map<String, Object> auditSnapshot() {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("title", title);
        s.put("assigneeId", assigneeId);
        s.put("assignerId", assignerId);
        s.put("priority", priority);
        s.put("placeText", placeText);
        s.put("status", status);
        s.put("slaState", slaState);
        s.put("dueAt", dueAt);
        s.put("tatMin", tatMin);
        s.put("doneRemark", doneRemark);
        s.put("cantDoReason", cantDoReason);
        s.put("reopenCount", reopenCount);
        return s;
    }

    public UUID getGroupId() {
        return groupId;
    }

    public String getTitle() {
        return title;
    }

    public String getDetails() {
        return details;
    }

    public UUID getTypeId() {
        return typeId;
    }

    public UUID getAssigneeId() {
        return assigneeId;
    }

    public UUID getAssignerId() {
        return assignerId;
    }

    public TaskPriority getPriority() {
        return priority;
    }

    public boolean isOutsideOffice() {
        return outsideOffice;
    }

    public String getEntityType() {
        return entityType;
    }

    public UUID getEntityId() {
        return entityId;
    }

    public String getAutoKey() {
        return autoKey;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public int getTatMin() {
        return tatMin;
    }

    public Instant getAmberAt() {
        return amberAt;
    }

    public Instant getDueAt() {
        return dueAt;
    }

    public Instant getEscalateAt() {
        return escalateAt;
    }

    public TaskStatus getStatus() {
        return status;
    }

    public SlaState getSlaState() {
        return slaState;
    }

    public boolean isEscalated() {
        return escalated;
    }

    public Instant getDoneAt() {
        return doneAt;
    }

    public String getDoneRemark() {
        return doneRemark;
    }

    public String getCantDoReason() {
        return cantDoReason;
    }

    public Instant getClosedAt() {
        return closedAt;
    }

    public int getReopenCount() {
        return reopenCount;
    }
}
