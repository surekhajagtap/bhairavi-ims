package in.bhairavi.app.attendance.application;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import in.bhairavi.app.attendance.domain.Attendance;
import in.bhairavi.app.attendance.domain.AttendanceStatus;
import in.bhairavi.app.attendance.infra.AttendanceRepository;
import in.bhairavi.app.identity.IdentityFacade;
import in.bhairavi.app.identity.UserSummary;
import in.bhairavi.app.settings.OfficeSettings;
import in.bhairavi.app.settings.SettingsFacade;
import in.bhairavi.app.shared.security.AuthUser;
import in.bhairavi.app.shared.security.DataScope;
import in.bhairavi.app.shared.time.BusinessTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Attendance views for the office (ATT-07): the day board (who is in, late, out on duty, not in yet, absent), the
 * monthly summary per person, and the nightly absent marking. Who must check in: active users with ATTENDANCE:MARK,
 * except the Super Admin. Salary is never changed by attendance (owner, 10 Dec 2026).
 */
@Service
public class AttendanceReports {

    private static final Logger log = LoggerFactory.getLogger(AttendanceReports.class);

    public enum DayType { WORKING, WEEKLY_OFF, HOLIDAY }

    /** IN_OFFICE, LATE, OUT_ON_DUTY, NOT_IN (today, no check-in yet), ABSENT, OFF (weekly off / holiday, no check-in). */
    public enum BoardState { IN_OFFICE, LATE, OUT_ON_DUTY, NOT_IN, ABSENT, OFF }

    public record BoardRow(UUID userId, String name, String role, BoardState state, Attendance record) {
    }

    public record Board(LocalDate date, DayType dayType, List<BoardRow> rows) {
    }

    /** One person's month. {@code workingDays} counts working days up to today (or the whole month if past). */
    public record MonthRow(UUID userId, String name, String role, int workingDays, int present, int late,
            int outOnDuty, int absent, long workedMin, int flagged) {
    }

    private final AttendanceRepository repository;
    private final IdentityFacade identity;
    private final SettingsFacade settings;
    private final Clock clock;

    AttendanceReports(AttendanceRepository repository, IdentityFacade identity, SettingsFacade settings, Clock clock) {
        this.repository = repository;
        this.identity = identity;
        this.settings = settings;
        this.clock = clock;
    }

    /** People who must check in, within the user's ATTENDANCE:VIEW scope, by name. */
    List<UserSummary> people(AuthUser actor) {
        DataScope scope = actor.scopeOf(AttendanceService.VIEW).orElseThrow(() -> new AccessDeniedException(AttendanceService.VIEW));
        Set<UUID> allowed = switch (scope) {
            case ALL -> null;
            case OWN -> Set.of(actor.userId());
            case TEAM -> {
                Set<UUID> ids = new HashSet<>(identity.teamMemberIds(actor.userId()));
                ids.add(actor.userId());
                yield ids;
            }
        };
        return required().stream().filter(u -> allowed == null || allowed.contains(u.id()))
                .sorted(Comparator.comparing(UserSummary::name, String.CASE_INSENSITIVE_ORDER)).toList();
    }

    private List<UserSummary> required() {
        return identity.usersWithPermission("ATTENDANCE:MARK").stream()
                .filter(UserSummary::active).filter(u -> !"SUPER_ADMIN".equals(u.role())).toList();
    }

    public DayType dayType(LocalDate d) {
        OfficeSettings o = settings.office();
        if (settings.isHoliday(d)) {
            return DayType.HOLIDAY;
        }
        return o.weeklyOff().contains(d.getDayOfWeek()) ? DayType.WEEKLY_OFF : DayType.WORKING;
    }

    @Transactional(readOnly = true)
    public Board board(AuthUser actor, LocalDate date) {
        LocalDate today = BusinessTime.today(clock);
        DayType type = dayType(date);
        Map<UUID, Attendance> byUser = new HashMap<>();
        repository.findByWorkDateOrderByInAt(date).forEach(a -> byUser.put(a.getUserId(), a));
        List<BoardRow> rows = new ArrayList<>();
        for (UserSummary u : people(actor)) {
            Attendance a = byUser.get(u.id());
            BoardState state;
            if (a == null || a.getStatus() == AttendanceStatus.ABSENT) {
                state = type != DayType.WORKING ? BoardState.OFF
                        : date.isBefore(today) || a != null ? BoardState.ABSENT : BoardState.NOT_IN;
            } else {
                state = switch (a.getStatus()) {
                    case LATE -> BoardState.LATE;
                    case OUT_ON_DUTY -> BoardState.OUT_ON_DUTY;
                    default -> BoardState.IN_OFFICE;
                };
            }
            rows.add(new BoardRow(u.id(), u.name(), u.role(), state, a));
        }
        return new Board(date, type, rows);
    }

    @Transactional(readOnly = true)
    public List<MonthRow> month(AuthUser actor, YearMonth month) {
        LocalDate today = BusinessTime.today(clock);
        LocalDate from = month.atDay(1);
        LocalDate to = month.atEndOfMonth();
        // Working days that are over (before today) count as absent when there was no check-in; today counts once in.
        List<LocalDate> working = new ArrayList<>();
        for (LocalDate d = from; !d.isAfter(to) && !d.isAfter(today); d = d.plusDays(1)) {
            if (dayType(d) == DayType.WORKING) {
                working.add(d);
            }
        }
        Map<UUID, List<Attendance>> byUser = new HashMap<>();
        repository.findByWorkDateBetween(from, to).forEach(a -> byUser.computeIfAbsent(a.getUserId(), k -> new ArrayList<>()).add(a));
        List<MonthRow> out = new ArrayList<>();
        for (UserSummary u : people(actor)) {
            List<Attendance> rows = byUser.getOrDefault(u.id(), List.of());
            Set<LocalDate> came = new HashSet<>();
            int present = 0, late = 0, duty = 0, flagged = 0;
            long minutes = 0;
            for (Attendance a : rows) {
                if (a.getStatus() == AttendanceStatus.ABSENT) {
                    continue;
                }
                came.add(a.getWorkDate());
                present++;
                if (a.getStatus() == AttendanceStatus.LATE) {
                    late++;
                }
                if (a.getStatus() == AttendanceStatus.OUT_ON_DUTY) {
                    duty++;
                }
                if (a.isFlagged()) {
                    flagged++;
                }
                minutes += a.getWorkedMin() == null ? 0 : a.getWorkedMin();
            }
            int absent = (int) working.stream().filter(d -> d.isBefore(today) && !came.contains(d)).count();
            out.add(new MonthRow(u.id(), u.name(), u.role(), working.size(), present, late, duty, absent, minutes, flagged));
        }
        return out;
    }

    /** The night after: working-day ABSENT rows for people who did not check in (idempotent). */
    @Transactional
    public int markAbsent(LocalDate day) {
        if (dayType(day) != DayType.WORKING) {
            return 0;
        }
        int n = 0;
        for (UserSummary u : required()) {
            Optional<Attendance> a = repository.findByUserIdAndWorkDate(u.id(), day);
            if (a.isEmpty()) {
                repository.save(Attendance.absent(u.id(), day));
                n++;
            }
        }
        if (n > 0) {
            log.info("Marked {} absent for {}", n, day);
        }
        return n;
    }
}
