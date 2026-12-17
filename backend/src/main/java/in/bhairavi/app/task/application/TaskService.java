package in.bhairavi.app.task.application;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import jakarta.persistence.criteria.Predicate;

import in.bhairavi.app.identity.IdentityFacade;
import in.bhairavi.app.identity.UserSummary;
import in.bhairavi.app.notification.Alert;
import in.bhairavi.app.notification.NotificationEvent;
import in.bhairavi.app.notification.NotificationFacade;
import in.bhairavi.app.shared.error.ApiException;
import in.bhairavi.app.shared.id.UuidV7;
import in.bhairavi.app.shared.security.AuthUser;
import in.bhairavi.app.shared.security.DataScope;
import in.bhairavi.app.shared.text.Texts;
import in.bhairavi.app.shared.time.BusinessTime;
import in.bhairavi.app.task.domain.ChecklistItem;
import in.bhairavi.app.task.domain.SlaState;
import in.bhairavi.app.task.domain.Task;
import in.bhairavi.app.task.domain.TaskPriority;
import in.bhairavi.app.task.domain.TaskStatus;
import in.bhairavi.app.task.domain.TaskType;
import in.bhairavi.app.task.infra.ChecklistRepository;
import in.bhairavi.app.task.infra.TaskRepository;
import in.bhairavi.app.task.infra.TaskTypeRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * To-dos (TASK-01..03, 05, 06, 09). Who may give to whom (TASK-02): TASK:ASSIGN with scope ALL → anyone, TEAM → own
 * team; everyone with TASK:CREATE → themselves. The person a to-do is given to changes its status; the person who gave
 * it accepts or reopens it. Unfinished to-dos stay on the list after their day, shown as late (TASK-09).
 */
@Service
public class TaskService implements in.bhairavi.app.task.TaskFacade {

    public static final String TASK_NOT_FOUND = "TASK_NOT_FOUND";
    public static final String TASK_ASSIGNEE_NOT_ALLOWED = "TASK_ASSIGNEE_NOT_ALLOWED";
    public static final String TASK_STATUS_INVALID = "TASK_STATUS_INVALID";
    public static final String TASK_REASON_REQUIRED = "TASK_REASON_REQUIRED";
    public static final String TASK_TIME_REQUIRED = "TASK_TIME_REQUIRED";
    public static final String TASK_TYPE_INVALID = "TASK_TYPE_INVALID";
    public static final String TASK_NOT_YOURS = "TASK_NOT_YOURS";
    public static final String ENTITY_TYPE = "TASK";
    static final String VIEW = "TASK:VIEW";
    static final String CREATE = "TASK:CREATE";
    static final String ASSIGN = "TASK:ASSIGN";
    static final String EDIT = "TASK:EDIT";
    private static final int DEFAULT_TAT_MIN = 480;
    private static final Logger log = LoggerFactory.getLogger(TaskService.class);

    /**
     * Board tabs. TODAY: my unfinished to-dos due by the end of today, late ones included (they roll over). LATER: mine
     * due after today. LATE: unfinished and past due, in my scope. GIVEN: given by me to others, not closed. FINISHED:
     * done, could not do or closed, in my scope. ALL: everything in my scope.
     */
    public enum View { TODAY, LATER, LATE, GIVEN, FINISHED, ALL }

    /** A new to-do; one copy per person. Either {@code tatMin} (or the type's default) or {@code dueAt}. */
    public record NewTask(String title, String details, UUID typeId, List<UUID> assigneeIds, TaskPriority priority,
            Integer tatMin, Instant dueAt, boolean outsideOffice, List<String> checklist, String placeText,
            java.math.BigDecimal placeLat, java.math.BigDecimal placeLng) {
    }

    private final TaskRepository tasks;
    private final TaskTypeRepository types;
    private final ChecklistRepository checklist;
    private final OfficeCalendar calendar;
    private final IdentityFacade identity;
    private final NotificationFacade alerts;
    private final Clock clock;
    private final in.bhairavi.app.files.FilesFacade files;

    TaskService(TaskRepository tasks, TaskTypeRepository types, ChecklistRepository checklist, OfficeCalendar calendar,
            IdentityFacade identity, NotificationFacade alerts, Clock clock, in.bhairavi.app.files.FilesFacade files) {
        this.files = files;
        this.tasks = tasks;
        this.types = types;
        this.checklist = checklist;
        this.calendar = calendar;
        this.identity = identity;
        this.alerts = alerts;
        this.clock = clock;
    }

    // ------------------------------------------------------------------------------------------ TASK-01, 02

    @Transactional
    public List<Task> create(AuthUser actor, NewTask n) {
        Set<UUID> people = new LinkedHashSet<>(n.assigneeIds() == null || n.assigneeIds().isEmpty()
                ? List.of(actor.userId()) : n.assigneeIds());
        Set<UUID> allowed = assignable(actor);
        for (UUID p : people) {
            if (!allowed.contains(p)) {
                throw new ApiException(HttpStatus.FORBIDDEN, TASK_ASSIGNEE_NOT_ALLOWED,
                        "You cannot give a to-do to this person.");
            }
        }
        TaskType type = null;
        if (n.typeId() != null) {
            type = types.findById(n.typeId()).filter(TaskType::isActive)
                    .orElseThrow(() -> ApiException.badRequest(TASK_TYPE_INVALID, "Choose a to-do type from the list."));
        }
        Instant now = clock.instant();
        Task.Timing timing;
        if (n.dueAt() != null) {
            if (!n.dueAt().isAfter(now)) {
                throw ApiException.badRequest(TASK_TIME_REQUIRED, "The finish time must be later than now.");
            }
            timing = calendar.until(now, n.dueAt());
        } else {
            Integer tat = n.tatMin() != null ? n.tatMin() : type != null ? type.getDefaultTatMin() : null;
            if (tat == null || tat <= 0) {
                throw ApiException.badRequest(TASK_TIME_REQUIRED, "Choose how many hours it may take, or a finish time.");
            }
            timing = calendar.forTat(now, tat);
        }
        UUID group = UuidV7.next();
        List<Task> made = new ArrayList<>();
        for (UUID p : people) {
            Task t = tasks.save(new Task(group, n.title().strip(), blankToNull(n.details()), type == null ? null : type.getId(),
                    p, actor.userId(), n.priority(), n.outsideOffice(), null, null, null, timing));
            if (n.outsideOffice()) {
                t.place(blankToNull(n.placeText()), n.placeLat(), n.placeLng());
            }
            int pos = 0;
            for (String line : n.checklist() == null ? List.<String>of() : n.checklist()) {
                if (line != null && !line.isBlank()) {
                    checklist.save(new ChecklistItem(t.getId(), pos++, line.strip()));
                }
            }
            made.add(t);
            if (!p.equals(actor.userId())) {
                notify(NotificationEvent.TASK_ASSIGNED, p, t, "task.new", actor.name(), null);
            }
        }
        return made;
    }

    /**
     * An automatic to-do (TASK-08), given by the app; nothing happens if one with this key exists. Inactive or unknown
     * people get none.
     */
    @Transactional
    public Optional<Task> createAuto(String autoKey, UUID assignee, String autoSource, String title, String details,
            String entityType, UUID entityId, Instant dueAt) {
        if (assignee == null || tasks.findByAutoKey(autoKey).isPresent()
                || identity.findUser(assignee).filter(UserSummary::active).isEmpty()) {
            return Optional.empty();
        }
        UUID typeId = types.findFirstByAutoSourceAndActiveTrue(autoSource).map(TaskType::getId).orElse(null);
        Instant now = clock.instant();
        Task.Timing timing = dueAt.isAfter(now) ? calendar.until(now, dueAt) : new Task.Timing(now, 0, now, now, now);
        Task t = tasks.save(new Task(UuidV7.next(), title, details, typeId, assignee, null, TaskPriority.NORMAL, false,
                entityType, entityId, autoKey, timing));
        log.info("Automatic to-do {} for {}", autoKey, assignee);
        return Optional.of(t);
    }

    /** Closes the open automatic to-dos of an entity (e.g. the payout was marked paid). */
    @Transactional
    public int closeAuto(String entityType, UUID entityId, String remark, UUID by) {
        List<Task> open = tasks.findOpenAuto(entityType, entityId);
        Instant now = clock.instant();
        open.forEach(t -> t.done(remark, now, by));
        return open.size();
    }

    /** People this user may give to-dos to (themselves included), by name. */
    @Transactional(readOnly = true)
    public List<UserSummary> assignableUsers(AuthUser actor) {
        Set<UUID> ids = assignable(actor);
        return identity.listUsers().stream().filter(UserSummary::active).filter(u -> ids.contains(u.id())).toList();
    }

    private Set<UUID> assignable(AuthUser actor) {
        Set<UUID> ids = new HashSet<>();
        if (actor.has(CREATE) || actor.has(ASSIGN)) {
            ids.add(actor.userId());
        }
        Optional<DataScope> scope = actor.scopeOf(ASSIGN);
        if (scope.isPresent()) {
            switch (scope.get()) {
                case ALL -> identity.listUsers().stream().filter(UserSummary::active).forEach(u -> ids.add(u.id()));
                case TEAM -> ids.addAll(identity.teamMemberIds(actor.userId()));
                case OWN -> {
                }
            }
        }
        return ids;
    }

    // ------------------------------------------------------------------------------------------ lists

    @Transactional(readOnly = true)
    public Page<Task> list(AuthUser actor, View view, Pageable pageable) {
        UUID me = actor.userId();
        Optional<List<UUID>> scope = scope(actor);
        Instant now = clock.instant();
        Instant endOfToday = BusinessTime.today(clock).plusDays(1).atStartOfDay(BusinessTime.IST).toInstant();
        Specification<Task> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            var open = root.get("status").in(TaskStatus.TODO, TaskStatus.IN_PROGRESS);
            switch (view == null ? View.ALL : view) {
                case TODAY -> {
                    p.add(cb.equal(root.get("assigneeId"), me));
                    p.add(open);
                    p.add(cb.lessThan(root.get("dueAt"), endOfToday));
                }
                case LATER -> {
                    p.add(cb.equal(root.get("assigneeId"), me));
                    p.add(open);
                    p.add(cb.greaterThanOrEqualTo(root.get("dueAt"), endOfToday));
                }
                case LATE -> {
                    p.add(open);
                    p.add(cb.lessThan(root.get("dueAt"), now));
                }
                case GIVEN -> {
                    p.add(cb.equal(root.get("assignerId"), me));
                    p.add(cb.notEqual(root.get("assigneeId"), me));
                    p.add(cb.notEqual(root.get("status"), TaskStatus.CLOSED));
                }
                case FINISHED -> p.add(root.get("status").in(TaskStatus.DONE, TaskStatus.CANT_DO, TaskStatus.CLOSED));
                case ALL -> {
                }
            }
            scope.ifPresent(ids -> p.add(cb.or(root.get("assigneeId").in(ids), cb.equal(root.get("assignerId"), me))));
            return cb.and(p.toArray(Predicate[]::new));
        };
        return tasks.findAll(spec, pageable);
    }

    @Transactional(readOnly = true)
    public Task get(AuthUser actor, UUID id) {
        return visible(actor, id);
    }

    @Transactional(readOnly = true)
    public List<ChecklistItem> checklist(UUID taskId) {
        return checklist.findByTaskIdOrderByPosition(taskId);
    }

    @Transactional(readOnly = true)
    public List<TaskType> types() {
        return types.findAllByOrderBySortOrderAscNameAsc();
    }

    @Transactional
    public TaskType saveType(UUID id, String name, int defaultTatMin, boolean active) {
        if (defaultTatMin <= 0) {
            throw ApiException.badRequest(TASK_TIME_REQUIRED, "The usual time must be more than zero.");
        }
        if (id == null) {
            return types.save(new TaskType(name.strip(), defaultTatMin, 100));
        }
        TaskType t = types.findById(id).orElseThrow(() -> ApiException.notFound(TASK_TYPE_INVALID, "To-do type not found."));
        t.change(name.strip(), defaultTatMin, active);
        return t;
    }

    // ------------------------------------------------------------------------------------------ TASK-03

    @Transactional
    public Task start(AuthUser actor, UUID id) {
        Task t = asWorker(actor, id);
        requireStatus(t, TaskStatus.TODO);
        t.start();
        return t;
    }

    @Transactional
    public Task done(AuthUser actor, UUID id, String remark) {
        Task t = asWorker(actor, id);
        requireStatus(t, TaskStatus.TODO, TaskStatus.IN_PROGRESS);
        t.done(blankToNull(remark), clock.instant(), actor.userId());
        if (t.getStatus() == TaskStatus.DONE) {
            notify(NotificationEvent.TASK_UPDATED, t.getAssignerId(), t, "task.done", actor.name(), null);
        }
        return t;
    }

    @Transactional
    public Task cantDo(AuthUser actor, UUID id, String reason) {
        Task t = asWorker(actor, id);
        requireStatus(t, TaskStatus.TODO, TaskStatus.IN_PROGRESS);
        String r = requireReason(reason);
        t.cantDo(r, clock.instant());
        UUID tell = t.selfCheck() ? null : t.getAssignerId();
        if (tell != null) {
            notify(NotificationEvent.TASK_UPDATED, tell, t, "task.cantDo", actor.name(), r);
        }
        return t;
    }

    /** The person who gave it (or an Admin) accepts a done / not-possible to-do: closed. */
    @Transactional
    public Task accept(AuthUser actor, UUID id) {
        Task t = asChecker(actor, id);
        requireStatus(t, TaskStatus.DONE, TaskStatus.CANT_DO);
        t.close(clock.instant(), actor.userId());
        return t;
    }

    /** Sent back to the person with a reason and a fresh TAT from now. */
    @Transactional
    public Task reopen(AuthUser actor, UUID id, String reason) {
        Task t = asChecker(actor, id);
        requireStatus(t, TaskStatus.DONE, TaskStatus.CANT_DO, TaskStatus.CLOSED);
        String r = requireReason(reason);
        int tat = t.getTatMin() > 0 ? t.getTatMin()
                : t.getTypeId() == null ? DEFAULT_TAT_MIN
                : types.findById(t.getTypeId()).map(TaskType::getDefaultTatMin).orElse(DEFAULT_TAT_MIN);
        t.reopen(r, calendar.forTat(clock.instant(), tat));
        if (!t.getAssigneeId().equals(actor.userId())) {
            notify(NotificationEvent.TASK_ASSIGNED, t.getAssigneeId(), t, "task.reopen", actor.name(), r);
        }
        return t;
    }

    @Transactional
    public ChecklistItem tick(AuthUser actor, UUID taskId, UUID itemId, boolean done) {
        Task t = visible(actor, taskId);
        if (!t.getAssigneeId().equals(actor.userId()) && !actor.userId().equals(t.getAssignerId())
                && actor.scopeOf(EDIT).filter(s -> s == DataScope.ALL).isEmpty()) {
            throw new ApiException(HttpStatus.FORBIDDEN, TASK_NOT_YOURS, "Only the people on this to-do can tick it.");
        }
        ChecklistItem item = checklist.findById(itemId).filter(i -> i.getTaskId().equals(taskId))
                .orElseThrow(TaskService::notFound);
        item.tick(done, actor.userId(), clock.instant());
        return item;
    }

    // ------------------------------------------------------------------------------------------ TASK-06 colours

    /**
     * Every 5 minutes: green → amber at 80 % of the TAT (alert to the person doing it), → red at the due time (alert
     * to the person who gave it), and 2 working hours later to the Super Admin.
     */
    @Transactional
    public int colours(Instant now) {
        List<Task> changing = tasks.findColourChanges(now);
        List<UUID> superAdmins = null;
        for (Task t : changing) {
            String key = t.getId() + ":" + t.getReopenCount();
            if (!t.getDueAt().isAfter(now) && t.getSlaState() != SlaState.RED) {
                t.colour(SlaState.RED);
                UUID boss = t.getAssignerId() == null ? t.getAssigneeId() : t.getAssignerId();
                notify(NotificationEvent.TASK_BREACHED, List.of(boss), t, "task.red", null, null, "TASK_RED:" + key);
            } else if (!t.getAmberAt().isAfter(now) && t.getSlaState() == SlaState.GREEN) {
                t.colour(SlaState.AMBER);
                notify(NotificationEvent.TASK_AMBER, List.of(t.getAssigneeId()), t, "task.amber", null, null,
                        "TASK_AMBER:" + key);
            }
            if (!t.isEscalated() && !t.getEscalateAt().isAfter(now)) {
                t.markEscalated();
                if (superAdmins == null) {
                    superAdmins = identity.usersWithRoles(Set.of("SUPER_ADMIN")).stream().map(UserSummary::id).toList();
                }
                notify(NotificationEvent.TASK_BREACHED, superAdmins, t, "task.escalate", null, null, "TASK_ESC:" + key);
            }
        }
        return changing.size();
    }

    /** Can this user change the status (start, done, can't do)? */
    public boolean canWork(AuthUser actor, Task t) {
        return t.getStatus().open() && (t.getAssigneeId().equals(actor.userId()) || editsFor(actor, t.getAssigneeId()));
    }

    /** Can this user accept or send back? */
    public boolean canCheck(AuthUser actor, Task t) {
        boolean checkable = t.getStatus() == TaskStatus.DONE || t.getStatus() == TaskStatus.CANT_DO
                || t.getStatus() == TaskStatus.CLOSED;
        return checkable && (actor.userId().equals(t.getAssignerId())
                || actor.scopeOf(EDIT).filter(sc -> sc == DataScope.ALL).isPresent());
    }

    @Transactional
    public in.bhairavi.app.files.FileInfo upload(AuthUser actor, UUID id, String kind,
            org.springframework.web.multipart.MultipartFile file) {
        Task t = visible(actor, id);
        if (!t.getAssigneeId().equals(actor.userId()) && !actor.userId().equals(t.getAssignerId())
                && !editsFor(actor, t.getAssigneeId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, TASK_NOT_YOURS, "Only the people on this to-do can add files.");
        }
        return files.uploadFor(file, ENTITY_TYPE, id, "PHOTO".equals(kind) ? "PHOTO" : "FILE");
    }

    @Transactional(readOnly = true)
    public List<in.bhairavi.app.files.FileInfo> files(UUID id) {
        return files.listFor(ENTITY_TYPE, id);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<in.bhairavi.app.task.TaskFacade.OutsideTask> outsideOfficeTask(UUID userId, LocalDate day) {
        Instant endOfDay = day.plusDays(1).atStartOfDay(BusinessTime.IST).toInstant();
        return tasks.findOpenOutside(userId, endOfDay).stream().findFirst()
                .map(t -> new in.bhairavi.app.task.TaskFacade.OutsideTask(t.getId(), t.getTitle()));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<in.bhairavi.app.task.TaskFacade.Place> place(UUID taskId) {
        return tasks.findById(taskId).map(t -> new in.bhairavi.app.task.TaskFacade.Place(t.getId(), t.getTitle(),
                t.getPlaceText(), t.getPlaceLat(), t.getPlaceLng()));
    }

    public LocalDate today() {
        return BusinessTime.today(clock);
    }

    // ------------------------------------------------------------------------------------------ helpers

    private void notify(NotificationEvent event, UUID to, Task t, String key, String actorName, String reason) {
        if (to != null) {
            notify(event, List.of(to), t, key, actorName, reason, null);
        }
    }

    private void notify(NotificationEvent event, List<UUID> to, Task t, String key, String actorName, String reason,
            String dedupe) {
        String assignee = identity.findUser(t.getAssigneeId()).map(UserSummary::name).orElse("");
        Object[] args = {t.getTitle(), actorName == null ? "" : actorName, Texts.dayTime(OfficeCalendar.ist(t.getDueAt())),
                assignee, reason == null ? "" : reason};
        alerts.send(event, to, Alert.of(Texts.get(key + ".title", args), Texts.get(key + ".message", args),
                "/tasks/" + t.getId()), ENTITY_TYPE, t.getId(), dedupe);
    }

    /** null = everything; else assignees I may see (me, plus my team for TEAM). Given-by-me is always visible. */
    private Optional<List<UUID>> scope(AuthUser actor) {
        DataScope scope = actor.scopeOf(VIEW).orElseThrow(() -> new AccessDeniedException(VIEW));
        return switch (scope) {
            case ALL -> Optional.empty();
            case OWN -> Optional.of(List.of(actor.userId()));
            case TEAM -> {
                List<UUID> ids = new ArrayList<>(identity.teamMemberIds(actor.userId()));
                ids.add(actor.userId());
                yield Optional.of(ids);
            }
        };
    }

    private Task visible(AuthUser actor, UUID id) {
        Task t = tasks.findById(id).orElseThrow(TaskService::notFound);
        Optional<List<UUID>> scope = scope(actor);
        if (scope.isPresent() && !scope.get().contains(t.getAssigneeId()) && !actor.userId().equals(t.getAssignerId())) {
            throw notFound();
        }
        return t;
    }

    /** The person doing it, or someone with TASK:EDIT over that person (Admin: ALL, Manager: TEAM). */
    private Task asWorker(AuthUser actor, UUID id) {
        Task t = visible(actor, id);
        if (!t.getAssigneeId().equals(actor.userId()) && !editsFor(actor, t.getAssigneeId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, TASK_NOT_YOURS, "Only the person doing this to-do can change it.");
        }
        return t;
    }

    /** The person who gave it, or an Admin with TASK:EDIT for everyone. */
    private Task asChecker(AuthUser actor, UUID id) {
        Task t = visible(actor, id);
        boolean giver = actor.userId().equals(t.getAssignerId());
        if (!giver && actor.scopeOf(EDIT).filter(s -> s == DataScope.ALL).isEmpty()) {
            throw new ApiException(HttpStatus.FORBIDDEN, TASK_NOT_YOURS, "Only the person who gave this to-do can check it.");
        }
        return t;
    }

    private boolean editsFor(AuthUser actor, UUID person) {
        Optional<DataScope> s = actor.scopeOf(EDIT);
        if (s.isEmpty()) {
            return false;
        }
        return switch (s.get()) {
            case ALL -> true;
            case TEAM -> identity.teamMemberIds(actor.userId()).contains(person);
            case OWN -> false;
        };
    }

    private static void requireStatus(Task t, TaskStatus... allowed) {
        for (TaskStatus s : allowed) {
            if (t.getStatus() == s) {
                return;
            }
        }
        throw ApiException.conflict(TASK_STATUS_INVALID, "This to-do has already changed. Please refresh the page.");
    }

    private static String requireReason(String reason) {
        if (reason == null || reason.isBlank()) {
            throw ApiException.badRequest(TASK_REASON_REQUIRED, "Please write the reason.");
        }
        return reason.strip();
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }

    private static ApiException notFound() {
        return ApiException.notFound(TASK_NOT_FOUND, "To-do not found.");
    }
}
