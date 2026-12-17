package in.bhairavi.app.task.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import in.bhairavi.app.files.FileInfo;
import in.bhairavi.app.task.domain.SlaState;
import in.bhairavi.app.task.domain.TaskPriority;
import in.bhairavi.app.task.domain.TaskStatus;

final class TaskDtos {

    private TaskDtos() {
    }

    /** Either {@code tatHours} (or the type's usual time) or {@code dueAt}. */
    record CreateRequest(@NotBlank @Size(max = 200) String title, @Size(max = 4000) String details, UUID typeId,
            @Size(max = 50) List<UUID> assigneeIds, TaskPriority priority,
            @Positive @Max(2000) Double tatHours, Instant dueAt, Boolean outsideOffice,
            @Size(max = 30) List<@Size(max = 200) String> checklist,
            @Size(max = 200) String placeText,
            @jakarta.validation.constraints.DecimalMin("-90") @jakarta.validation.constraints.DecimalMax("90") java.math.BigDecimal placeLat,
            @jakarta.validation.constraints.DecimalMin("-180") @jakarta.validation.constraints.DecimalMax("180") java.math.BigDecimal placeLng) {
    }

    record RemarkRequest(@Size(max = 2000) String remark) {
    }

    record ReasonRequest(@Size(max = 2000) String reason) {
    }

    record TickRequest(Boolean done) {
    }

    record TypeRequest(@NotBlank @Size(max = 60) String name, @NotNull @Positive @Max(2000) Double usualHours,
            Boolean active) {
    }

    record Person(UUID id, String name) {
    }

    record TypeResponse(UUID id, String name, int defaultTatMin, boolean active) {
    }

    record ChecklistLine(UUID id, String text, boolean done) {
    }

    /** A to-do. {@code canWork}: you may start / finish it; {@code canCheck}: you may accept or send it back. */
    record TaskResponse(UUID id, UUID groupId, String title, String details, TypeResponse type, Person assignee,
            Person assigner, TaskPriority priority, boolean outsideOffice, TaskStatus status, SlaState slaState,
            Instant startedAt, int tatMin, Instant dueAt, Instant doneAt, String doneRemark, String cantDoReason,
            Instant closedAt, int reopenCount, boolean automatic, String link, boolean canWork, boolean canCheck,
            String placeText, java.math.BigDecimal placeLat, java.math.BigDecimal placeLng,
            List<ChecklistLine> checklist, List<FileInfo> files) {
    }
}
