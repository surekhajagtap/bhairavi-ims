package in.bhairavi.app.attendance.application;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import in.bhairavi.app.attendance.domain.Attendance;
import in.bhairavi.app.attendance.domain.AttendanceRules;
import in.bhairavi.app.attendance.domain.AttendanceStatus;
import in.bhairavi.app.attendance.domain.GeoFence;
import in.bhairavi.app.attendance.infra.AttendanceRepository;
import in.bhairavi.app.identity.IdentityFacade;
import in.bhairavi.app.settings.OfficeSettings;
import in.bhairavi.app.settings.SettingsFacade;
import in.bhairavi.app.shared.error.ApiException;
import in.bhairavi.app.shared.security.AuthUser;
import in.bhairavi.app.shared.security.DataScope;
import in.bhairavi.app.shared.time.BusinessTime;
import in.bhairavi.app.task.TaskFacade;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Check-in and check-out (ATT-02..05; TRD 6.4). The server's clock decides the time and the day; the phone sends
 * position, accuracy and whether the location is mocked. Inside the office circle → PRESENT, or LATE after start +
 * grace (reason required). Outside the circle only with an outside-office to-do for today → OUT_ON_DUTY (no late rule:
 * the day starts at the task). Mocked or weak GPS is saved but flagged for the Admin.
 */
@Service
public class AttendanceService implements in.bhairavi.app.attendance.AttendanceFacade {

    public static final String OFFICE_NOT_SET = "OFFICE_NOT_SET";
    public static final String OUTSIDE_OFFICE = "OUTSIDE_OFFICE";
    public static final String LATE_REASON_REQUIRED = "LATE_REASON_REQUIRED";
    public static final String ALREADY_CHECKED_IN = "ALREADY_CHECKED_IN";
    public static final String NOT_CHECKED_IN = "NOT_CHECKED_IN";
    public static final String ALREADY_CHECKED_OUT = "ALREADY_CHECKED_OUT";
    static final String VIEW = "ATTENDANCE:VIEW";

    /** What the phone sends. */
    public record Reading(BigDecimal lat, BigDecimal lng, Double accuracyM, boolean mocked, String lateReason) {
    }

    /** Today for the app: whether the office is set, the office circle and my record. */
    public record Today(LocalDate date, boolean officeSet, boolean required, boolean workingDay, Attendance record,
            Integer radiusM) {
    }

    private final AttendanceRepository repository;
    private final SettingsFacade settings;
    private final TaskFacade tasks;
    private final IdentityFacade identity;
    private final Clock clock;

    AttendanceService(AttendanceRepository repository, SettingsFacade settings, TaskFacade tasks,
            IdentityFacade identity, Clock clock) {
        this.repository = repository;
        this.settings = settings;
        this.tasks = tasks;
        this.identity = identity;
        this.clock = clock;
    }

    @Transactional
    public Attendance checkIn(AuthUser actor, Reading r) {
        return checkIn(actor, r, clock.instant());
    }

    /** {@code now} is the server time (a parameter only so tests can use a fixed time). */
    @Transactional
    public Attendance checkIn(AuthUser actor, Reading r, Instant now) {
        OfficeSettings office = office();
        LocalDate day = BusinessTime.today(Clock.fixed(now, BusinessTime.IST));
        if (repository.findByUserIdAndWorkDate(actor.userId(), day).isPresent()) {
            throw ApiException.conflict(ALREADY_CHECKED_IN, "You have already checked in today.");
        }
        GeoFence.Check where = fence(office).check(r.lat().doubleValue(), r.lng().doubleValue(), r.accuracyM());
        String flag = AttendanceRules.flag(r.mocked(), r.accuracyM());
        int distance = (int) Math.round(where.distanceM());
        Attendance a;
        if (where.inside()) {
            AttendanceRules rules = new AttendanceRules(office.officeStart(), office.graceMin());
            boolean late = workingDay(office, day) && rules.isLate(now);
            String reason = blankToNull(r.lateReason());
            if (late && reason == null) {
                throw ApiException.badRequest(LATE_REASON_REQUIRED, "You are " + rules.minutesLate(now)
                        + " minutes late. Please write the reason.");
            }
            a = Attendance.checkIn(actor.userId(), day, now, fix(r), distance,
                    late ? AttendanceStatus.LATE : AttendanceStatus.PRESENT, late ? (int) rules.minutesLate(now) : 0,
                    late ? reason : null, null, flag);
        } else {
            Optional<TaskFacade.OutsideTask> task = tasks.outsideOfficeTask(actor.userId(), day);
            if (task.isEmpty()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, OUTSIDE_OFFICE, "You are " + km(where.distanceM())
                        + " from the office. Please come within " + office.radiusM()
                        + " m of the office, or ask for an outside-office to-do.");
            }
            a = Attendance.checkIn(actor.userId(), day, now, fix(r), distance, AttendanceStatus.OUT_ON_DUTY, 0, null,
                    task.get().id(), flag);
        }
        return repository.save(a);
    }

    @Transactional
    public Attendance checkOut(AuthUser actor, Reading r) {
        return checkOut(actor, r, clock.instant());
    }

    @Transactional
    public Attendance checkOut(AuthUser actor, Reading r, Instant now) {
        OfficeSettings office = office();
        LocalDate day = BusinessTime.today(Clock.fixed(now, BusinessTime.IST));
        Attendance a = repository.findByUserIdAndWorkDate(actor.userId(), day)
                .orElseThrow(() -> ApiException.conflict(NOT_CHECKED_IN, "You have not checked in today."));
        if (a.getOutAt() != null) {
            throw ApiException.conflict(ALREADY_CHECKED_OUT, "You have already checked out today.");
        }
        GeoFence.Check where = fence(office).check(r.lat().doubleValue(), r.lng().doubleValue(), r.accuracyM());
        a.checkOut(now, fix(r), (int) Math.round(where.distanceM()), AttendanceRules.flag(r.mocked(), r.accuracyM()));
        return a;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean presentAt(UUID userId, Instant at) {
        LocalDate day = at.atZone(BusinessTime.IST).toLocalDate();
        return repository.findByUserIdAndWorkDate(userId, day)
                .filter(a -> a.getStatus() != AttendanceStatus.ABSENT && a.getInAt() != null)
                .filter(a -> !a.getInAt().isAfter(at) && (a.getOutAt() == null || !a.getOutAt().isBefore(at)))
                .isPresent();
    }

    @Transactional(readOnly = true)
    public Today today(AuthUser actor) {
        OfficeSettings o = settings.office();
        LocalDate day = BusinessTime.today(clock);
        return new Today(day, o.isConfigured(), !"SUPER_ADMIN".equals(actor.role()), workingDay(o, day),
                repository.findByUserIdAndWorkDate(actor.userId(), day).orElse(null), o.radiusM());
    }

    /** My month (ATT-07). */
    @Transactional(readOnly = true)
    public List<Attendance> month(UUID userId, YearMonth month) {
        return repository.findByUserIdAndWorkDateBetweenOrderByWorkDate(userId, month.atDay(1), month.atEndOfMonth());
    }

    /** A person's month, if the user may see them (OWN: self, TEAM: own team, ALL). */
    @Transactional(readOnly = true)
    public List<Attendance> month(AuthUser actor, UUID userId, YearMonth month) {
        if (!visibleUsers(actor).map(ids -> ids.contains(userId)).orElse(true)) {
            throw ApiException.notFound("ATTENDANCE_NOT_FOUND", "Attendance not found.");
        }
        return month(userId, month);
    }

    /** Everyone the user may see on one date. */
    @Transactional(readOnly = true)
    public List<Attendance> day(AuthUser actor, LocalDate date) {
        Optional<List<UUID>> ids = visibleUsers(actor);
        return ids.isEmpty() ? repository.findByWorkDateOrderByInAt(date)
                : repository.findByWorkDateAndUserIdInOrderByInAt(date, ids.get());
    }

    // ------------------------------------------------------------------------------------------ helpers

    private Optional<List<UUID>> visibleUsers(AuthUser actor) {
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

    private OfficeSettings office() {
        OfficeSettings o = settings.office();
        if (!o.isConfigured()) {
            throw ApiException.conflict(OFFICE_NOT_SET,
                    "The office location is not set yet. Please ask the Super Admin to set it in Settings → Office.");
        }
        return o;
    }

    private boolean workingDay(OfficeSettings o, LocalDate day) {
        return !o.weeklyOff().contains(day.getDayOfWeek()) && !settings.isHoliday(day);
    }

    private static GeoFence fence(OfficeSettings o) {
        return new GeoFence(o.officeLat().doubleValue(), o.officeLng().doubleValue(), o.radiusM());
    }

    private static Attendance.Fix fix(Reading r) {
        return new Attendance.Fix(r.lat(), r.lng(), r.accuracyM(), r.mocked());
    }

    /** "230 m" or "2.4 km". */
    static String km(double m) {
        return m < 1000 ? Math.round(m) + " m" : String.format(java.util.Locale.ROOT, "%.1f km", m / 1000);
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}
