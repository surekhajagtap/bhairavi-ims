package in.bhairavi.app.task.api;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.validation.Valid;

import in.bhairavi.app.files.FileInfo;
import in.bhairavi.app.identity.IdentityFacade;
import in.bhairavi.app.identity.UserSummary;
import in.bhairavi.app.shared.security.AuthUser;
import in.bhairavi.app.shared.security.CurrentUser;
import in.bhairavi.app.shared.web.PageResponse;
import in.bhairavi.app.task.api.TaskDtos.ChecklistLine;
import in.bhairavi.app.task.api.TaskDtos.CreateRequest;
import in.bhairavi.app.task.api.TaskDtos.Person;
import in.bhairavi.app.task.api.TaskDtos.ReasonRequest;
import in.bhairavi.app.task.api.TaskDtos.RemarkRequest;
import in.bhairavi.app.task.api.TaskDtos.TaskResponse;
import in.bhairavi.app.task.api.TaskDtos.TickRequest;
import in.bhairavi.app.task.api.TaskDtos.TypeRequest;
import in.bhairavi.app.task.api.TaskDtos.TypeResponse;
import in.bhairavi.app.task.application.TaskService;
import in.bhairavi.app.task.domain.Task;
import in.bhairavi.app.task.domain.TaskType;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "To-dos")
class TaskController {

    private final TaskService tasks;
    private final IdentityFacade identity;

    TaskController(TaskService tasks, IdentityFacade identity) {
        this.tasks = tasks;
        this.identity = identity;
    }

    @Operation(summary = "To-do board: TODAY (mine, late ones included), LATER, LATE, GIVEN (by me), FINISHED, ALL")
    @GetMapping("/tasks")
    @PreAuthorize("hasAuthority('TASK:VIEW')")
    PageResponse<TaskResponse> list(@RequestParam(defaultValue = "TODAY") TaskService.View view,
            @ParameterObject @PageableDefault(size = 100, sort = "dueAt", direction = Sort.Direction.ASC) Pageable pageable) {
        AuthUser me = CurrentUser.require();
        Map<UUID, String> names = new HashMap<>();
        Map<UUID, TypeResponse> types = types();
        return PageResponse.of(tasks.list(me, view, pageable), t -> response(me, t, names, types, false));
    }

    @Operation(summary = "One to-do with its checklist and files")
    @GetMapping("/tasks/{id}")
    @PreAuthorize("hasAuthority('TASK:VIEW')")
    TaskResponse get(@PathVariable UUID id) {
        AuthUser me = CurrentUser.require();
        return response(me, tasks.get(me, id), new HashMap<>(), types(), true);
    }

    @Operation(summary = "Give a to-do to one or many people (TASK-01, 02); one copy per person")
    @PostMapping("/tasks")
    @PreAuthorize("hasAuthority('TASK:CREATE') or hasAuthority('TASK:ASSIGN')")
    ResponseEntity<List<TaskResponse>> create(@Valid @RequestBody CreateRequest r) {
        AuthUser me = CurrentUser.require();
        Integer tat = r.tatHours() == null ? null : (int) Math.round(r.tatHours() * 60);
        List<Task> made = tasks.create(me, new TaskService.NewTask(r.title(), r.details(), r.typeId(), r.assigneeIds(),
                r.priority(), tat, r.dueAt(), Boolean.TRUE.equals(r.outsideOffice()), r.checklist(), r.placeText(),
                r.placeLat(), r.placeLng()));
        Map<UUID, String> names = new HashMap<>();
        Map<UUID, TypeResponse> types = types();
        return ResponseEntity.status(HttpStatus.CREATED).body(made.stream().map(t -> response(me, t, names, types, false)).toList());
    }

    @Operation(summary = "People I may give to-dos to (myself included)")
    @GetMapping("/tasks/people")
    @PreAuthorize("hasAuthority('TASK:CREATE') or hasAuthority('TASK:ASSIGN')")
    List<Person> people() {
        return tasks.assignableUsers(CurrentUser.require()).stream().map(u -> new Person(u.id(), u.name())).toList();
    }

    @Operation(summary = "Start working on it")
    @PostMapping("/tasks/{id}/start")
    @PreAuthorize("hasAuthority('TASK:EDIT')")
    TaskResponse start(@PathVariable UUID id) {
        AuthUser me = CurrentUser.require();
        return detail(me, tasks.start(me, id));
    }

    @Operation(summary = "Done, with an optional remark (TASK-03)")
    @PostMapping("/tasks/{id}/done")
    @PreAuthorize("hasAuthority('TASK:EDIT')")
    TaskResponse done(@PathVariable UUID id, @Valid @RequestBody(required = false) RemarkRequest r) {
        AuthUser me = CurrentUser.require();
        return detail(me, tasks.done(me, id, r == null ? null : r.remark()));
    }

    @Operation(summary = "Can't do, with the reason (TASK-03)")
    @PostMapping("/tasks/{id}/cant-do")
    @PreAuthorize("hasAuthority('TASK:EDIT')")
    TaskResponse cantDo(@PathVariable UUID id, @Valid @RequestBody ReasonRequest r) {
        AuthUser me = CurrentUser.require();
        return detail(me, tasks.cantDo(me, id, r.reason()));
    }

    @Operation(summary = "The person who gave it accepts the work: closed")
    @PostMapping("/tasks/{id}/accept")
    @PreAuthorize("hasAuthority('TASK:ASSIGN') or hasAuthority('TASK:EDIT')")
    TaskResponse accept(@PathVariable UUID id) {
        AuthUser me = CurrentUser.require();
        return detail(me, tasks.accept(me, id));
    }

    @Operation(summary = "The person who gave it sends it back with a reason; time starts again")
    @PostMapping("/tasks/{id}/reopen")
    @PreAuthorize("hasAuthority('TASK:ASSIGN') or hasAuthority('TASK:EDIT')")
    TaskResponse reopen(@PathVariable UUID id, @Valid @RequestBody ReasonRequest r) {
        AuthUser me = CurrentUser.require();
        return detail(me, tasks.reopen(me, id, r.reason()));
    }

    @Operation(summary = "Tick or untick a checklist line")
    @PatchMapping("/tasks/{id}/checklist/{itemId}")
    @PreAuthorize("hasAuthority('TASK:EDIT')")
    TaskResponse tick(@PathVariable UUID id, @PathVariable UUID itemId, @RequestBody TickRequest r) {
        AuthUser me = CurrentUser.require();
        tasks.tick(me, id, itemId, Boolean.TRUE.equals(r.done()));
        return detail(me, tasks.get(me, id));
    }

    @Operation(summary = "Add a photo (kind=PHOTO) or another file (kind=FILE): PDF, JPG or PNG up to 5 MB")
    @PostMapping(path = "/tasks/{id}/files", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('TASK:EDIT')")
    ResponseEntity<FileInfo> upload(@PathVariable UUID id, @RequestParam(defaultValue = "PHOTO") String kind,
            @RequestPart("file") MultipartFile file) {
        return ResponseEntity.status(HttpStatus.CREATED).body(tasks.upload(CurrentUser.require(), id, kind, file));
    }

    @Operation(summary = "To-do types with their usual time (TASK-05)")
    @GetMapping("/task-types")
    @PreAuthorize("hasAuthority('TASK:VIEW')")
    List<TypeResponse> listTypes() {
        return tasks.types().stream().map(TaskController::type).toList();
    }

    @Operation(summary = "Add a to-do type (Super Admin)")
    @PostMapping("/task-types")
    @PreAuthorize("hasAuthority('SETTINGS:EDIT')")
    ResponseEntity<TypeResponse> addType(@Valid @RequestBody TypeRequest r) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(type(tasks.saveType(null, r.name(), (int) Math.round(r.usualHours() * 60), true)));
    }

    @Operation(summary = "Change a to-do type (Super Admin)")
    @PutMapping("/task-types/{id}")
    @PreAuthorize("hasAuthority('SETTINGS:EDIT')")
    TypeResponse changeType(@PathVariable UUID id, @Valid @RequestBody TypeRequest r) {
        return type(tasks.saveType(id, r.name(), (int) Math.round(r.usualHours() * 60), !Boolean.FALSE.equals(r.active())));
    }

    // ------------------------------------------------------------------------------------------ mapping

    private TaskResponse detail(AuthUser me, Task t) {
        return response(me, t, new HashMap<>(), types(), true);
    }

    private TaskResponse response(AuthUser me, Task t, Map<UUID, String> names, Map<UUID, TypeResponse> types,
            boolean full) {
        List<ChecklistLine> lines = full ? tasks.checklist(t.getId()).stream()
                .map(i -> new ChecklistLine(i.getId(), i.getText(), i.isDone())).toList() : List.of();
        List<FileInfo> files = full ? tasks.files(t.getId()) : List.of();
        String link = "INVESTOR".equals(t.getEntityType()) ? "/investors/" + t.getEntityId()
                : "PAYOUT".equals(t.getEntityType()) ? "/payouts?due=TODAY" : null;
        return new TaskResponse(t.getId(), t.getGroupId(), t.getTitle(), t.getDetails(),
                t.getTypeId() == null ? null : types.get(t.getTypeId()), person(t.getAssigneeId(), names),
                person(t.getAssignerId(), names), t.getPriority(), t.isOutsideOffice(), t.getStatus(), t.getSlaState(),
                t.getStartedAt(), t.getTatMin(), t.getDueAt(), t.getDoneAt(), t.getDoneRemark(), t.getCantDoReason(),
                t.getClosedAt(), t.getReopenCount(), t.getAutoKey() != null, link, tasks.canWork(me, t),
                tasks.canCheck(me, t), t.getPlaceText(), t.getPlaceLat(), t.getPlaceLng(), lines, files);
    }

    private Person person(UUID id, Map<UUID, String> names) {
        if (id == null) {
            return null;
        }
        return new Person(id, names.computeIfAbsent(id, i -> identity.findUser(i).map(UserSummary::name).orElse("")));
    }

    private Map<UUID, TypeResponse> types() {
        Map<UUID, TypeResponse> m = new HashMap<>();
        tasks.types().forEach(t -> m.put(t.getId(), type(t)));
        return m;
    }

    private static TypeResponse type(TaskType t) {
        return new TypeResponse(t.getId(), t.getName(), t.getDefaultTatMin(), t.isActive());
    }
}
