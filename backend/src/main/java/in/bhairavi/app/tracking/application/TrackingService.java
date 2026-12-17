package in.bhairavi.app.tracking.application;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import in.bhairavi.app.audit.AuditFacade;
import in.bhairavi.app.identity.IdentityFacade;
import in.bhairavi.app.identity.UserSummary;
import in.bhairavi.app.notification.NotificationEvent;
import in.bhairavi.app.notification.NotificationFacade;
import in.bhairavi.app.settings.OfficeSettings;
import in.bhairavi.app.settings.SettingsFacade;
import in.bhairavi.app.settings.TrackingSettings;
import in.bhairavi.app.shared.error.ApiException;
import in.bhairavi.app.shared.id.UuidV7;
import in.bhairavi.app.shared.security.AuthUser;
import in.bhairavi.app.shared.time.BusinessTime;
import in.bhairavi.app.task.TaskFacade;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Location tracking (ADR-005): config for the phone, consent, upload, route of a day, clean-up, gap alerts. */
@Service
public class TrackingService {

    public static final String CONSENT_VERSION = "2026-12-16";
    public static final String TRACKING_OFF = "TRACKING_OFF";
    public static final String CONSENT_REQUIRED = "TRACKING_CONSENT_REQUIRED";
    static final double TASK_PLACE_FAR_M = 500;
    private static final Logger log = LoggerFactory.getLogger(TrackingService.class);

    /** For the phone: send points now?, how often, does the person still need to agree? */
    public record Config(boolean enabled, String mode, int intervalMin, boolean consentNeeded, String consentVersion,
            boolean activeNow, LocalTime officeStart, LocalTime officeEnd) {
    }

    public record Point(Instant recordedAt, BigDecimal lat, BigDecimal lng, Double accuracyM, boolean mocked,
            String source, UUID taskId) {
    }

    public record UploadResult(int saved, int skipped) {
    }

    public record RoutePoint(Instant at, BigDecimal lat, BigDecimal lng, Double accuracyM, boolean mocked, String source,
            UUID taskId) {
    }

    public record Gap(Instant from, Instant to, long minutes) {
    }

    /** Proof for an outside-office to-do: where the person was at start / reached / done, and how far from the place. */
    public record TaskProof(UUID taskId, String title, String place, String source, Instant at, BigDecimal lat,
            BigDecimal lng, Integer metresFromPlace, boolean far) {
    }

    public record Route(UUID userId, String name, LocalDate date, List<RoutePoint> points, List<Gap> gaps,
            double distanceKm, List<TaskProof> tasks, boolean consent) {
    }

    private final JdbcClient jdbc;
    private final SettingsFacade settings;
    private final TaskFacade tasks;
    private final in.bhairavi.app.attendance.AttendanceFacade attendance;
    private final IdentityFacade identity;
    private final NotificationFacade alerts;
    private final AuditFacade audit;
    private final Clock clock;

    TrackingService(JdbcClient jdbc, SettingsFacade settings, TaskFacade tasks, IdentityFacade identity,
            NotificationFacade alerts, AuditFacade audit, Clock clock, in.bhairavi.app.attendance.AttendanceFacade attendance) {
        this.attendance = attendance;
        this.jdbc = jdbc;
        this.settings = settings;
        this.tasks = tasks;
        this.identity = identity;
        this.alerts = alerts;
        this.audit = audit;
        this.clock = clock;
    }

    // ------------------------------------------------------------------------------------------ phone

    @Transactional(readOnly = true)
    public Config config(AuthUser actor) {
        TrackingSettings t = settings.tracking();
        OfficeSettings o = settings.office();
        boolean consent = hasConsent(actor.userId());
        boolean active = t.enabled() && consent && allowed(actor.userId(), clock.instant(), null);
        return new Config(t.enabled(), t.mode(), t.intervalMin(), t.enabled() && !consent, CONSENT_VERSION, active,
                o.officeStart(), o.officeEnd());
    }

    @Transactional
    public void consent(AuthUser actor, String version) {
        jdbc.sql("""
                INSERT INTO tracking_consent (user_id, agreed_at, text_version) VALUES (:u, :at, :v)
                ON CONFLICT (user_id) DO UPDATE SET agreed_at = EXCLUDED.agreed_at, text_version = EXCLUDED.text_version,
                                                    withdrawn_at = NULL
                """).param("u", actor.userId()).param("at", Timestamp.from(clock.instant()))
                .param("v", version == null ? CONSENT_VERSION : version).update();
        audit.record("CONSENT", "LOCATION_TRACKING", actor.userId(), null, Map.of("version", CONSENT_VERSION));
    }

    @Transactional
    public void withdraw(AuthUser actor) {
        jdbc.sql("UPDATE tracking_consent SET withdrawn_at = :at WHERE user_id = :u AND withdrawn_at IS NULL")
                .param("at", Timestamp.from(clock.instant())).param("u", actor.userId()).update();
        audit.record("CONSENT_WITHDRAWN", "LOCATION_TRACKING", actor.userId(), null, Map.of());
    }

    /**
     * Points from the phone (the queue may hold hours of points after no network). Points outside the allowed time
     * are not kept – the server decides, not the phone.
     */
    @Transactional
    public UploadResult upload(AuthUser actor, List<Point> points) {
        TrackingSettings t = settings.tracking();
        if (!t.enabled()) {
            throw ApiException.conflict(TRACKING_OFF, "Location sharing is switched off by the office.");
        }
        if (!hasConsent(actor.userId())) {
            throw ApiException.conflict(CONSENT_REQUIRED, "Please agree to location sharing first.");
        }
        Instant now = clock.instant();
        int saved = 0, skipped = 0;
        for (Point p : points) {
            boolean taskPoint = p.source() != null && p.source().startsWith("TASK_");
            boolean sane = p.recordedAt() != null && !p.recordedAt().isAfter(now.plus(Duration.ofMinutes(5)))
                    && p.recordedAt().isAfter(now.minus(Duration.ofDays(7)));
            if (!sane || (!taskPoint && !allowed(actor.userId(), p.recordedAt(), t))) {
                skipped++;
                continue;
            }
            saved += jdbc.sql("""
                    INSERT INTO location_point (id, user_id, recorded_at, received_at, lat, lng, accuracy_m, mocked, source, task_id)
                    VALUES (:id, :u, :at, :now, :lat, :lng, :acc, :mocked, :src, :task)
                    ON CONFLICT (user_id, recorded_at, source) DO NOTHING
                    """).param("id", UuidV7.next()).param("u", actor.userId()).param("at", Timestamp.from(p.recordedAt()))
                    .param("now", Timestamp.from(now)).param("lat", p.lat()).param("lng", p.lng())
                    .param("acc", p.accuracyM() == null ? null : BigDecimal.valueOf(p.accuracyM()))
                    .param("mocked", p.mocked()).param("src", p.source() == null ? "BACKGROUND" : p.source())
                    .param("task", p.taskId()).update();
        }
        return new UploadResult(saved, skipped);
    }

    /**
     * Owner, 16 Dec 2026: only in working time and only when the person is present – a working day (not weekly off,
     * not a holiday), within office hours, and checked in (in the office or out on duty) or with an open
     * outside-office to-do. Never outside office hours.
     */
    boolean allowed(UUID userId, Instant at, TrackingSettings t) {
        TrackingSettings s = t == null ? settings.tracking() : t;
        if (!s.enabled()) {
            return false;
        }
        ZonedDateTime z = at.atZone(BusinessTime.IST);
        LocalDate day = z.toLocalDate();
        OfficeSettings o = settings.office();
        if (o.weeklyOff().contains(day.getDayOfWeek()) || settings.isHoliday(day)) {
            return false;
        }
        LocalTime start = o.officeStart() == null ? LocalTime.of(8, 0) : o.officeStart();
        LocalTime end = o.officeEnd() == null ? LocalTime.of(19, 0) : o.officeEnd();
        if (z.toLocalTime().isBefore(start) || z.toLocalTime().isAfter(end)) {
            return false;
        }
        return attendance.presentAt(userId, at) || tasks.outsideOfficeTask(userId, day).isPresent();
    }

    private boolean hasConsent(UUID userId) {
        return jdbc.sql("SELECT count(*) FROM tracking_consent WHERE user_id = :u AND withdrawn_at IS NULL")
                .param("u", userId).query(Long.class).single() > 0;
    }

    // ------------------------------------------------------------------------------------------ office

    /** The route of one person on one IST date (Admin / Super Admin only). The view is logged, without coordinates. */
    @Transactional
    public Route route(AuthUser actor, UUID userId, LocalDate date) {
        UserSummary user = identity.findUser(userId)
                .orElseThrow(() -> ApiException.notFound("USER_NOT_FOUND", "User not found."));
        Instant from = date.atStartOfDay(BusinessTime.IST).toInstant();
        Instant to = date.plusDays(1).atStartOfDay(BusinessTime.IST).toInstant();
        List<RoutePoint> points = jdbc.sql("""
                SELECT recorded_at, lat, lng, accuracy_m, mocked, source, task_id FROM location_point
                WHERE user_id = :u AND recorded_at >= :from AND recorded_at < :to ORDER BY recorded_at
                """).param("u", userId).param("from", Timestamp.from(from)).param("to", Timestamp.from(to))
                .query((rs, n) -> new RoutePoint(rs.getTimestamp(1).toInstant(), rs.getBigDecimal(2), rs.getBigDecimal(3),
                        rs.getBigDecimal(4) == null ? null : rs.getBigDecimal(4).doubleValue(), rs.getBoolean(5),
                        rs.getString(6), rs.getObject(7, UUID.class)))
                .list();
        int interval = settings.tracking().intervalMin();
        long gapAfter = Math.max(30, interval * 2L);
        List<Gap> gaps = new ArrayList<>();
        double metres = 0;
        RoutePoint prev = null;
        for (RoutePoint p : points) {
            if (prev != null) {
                long min = Duration.between(prev.at(), p.at()).toMinutes();
                if (min >= gapAfter) {
                    gaps.add(new Gap(prev.at(), p.at(), min));
                }
                if (good(prev) && good(p)) {
                    metres += distanceM(prev.lat(), prev.lng(), p.lat(), p.lng());
                }
            }
            prev = p;
        }
        List<TaskProof> proofs = new ArrayList<>();
        Map<UUID, Optional<TaskFacade.Place>> places = new LinkedHashMap<>();
        for (RoutePoint p : points) {
            if (p.taskId() == null) {
                continue;
            }
            Optional<TaskFacade.Place> place = places.computeIfAbsent(p.taskId(), tasks::place);
            Integer away = place.filter(x -> x.lat() != null && x.lng() != null)
                    .map(x -> (int) Math.round(distanceM(x.lat(), x.lng(), p.lat(), p.lng()))).orElse(null);
            proofs.add(new TaskProof(p.taskId(), place.map(TaskFacade.Place::title).orElse(""),
                    place.map(TaskFacade.Place::placeText).orElse(null), p.source(), p.at(), p.lat(), p.lng(), away,
                    away != null && away > TASK_PLACE_FAR_M));
        }
        audit.record("VIEW", "LOCATION_ROUTE", userId, null, Map.of("date", date.toString(), "points", points.size()));
        return new Route(userId, user.name(), date, points, gaps, Math.round(metres / 100.0) / 10.0, proofs,
                hasConsent(userId));
    }

    private static boolean good(RoutePoint p) {
        return p.accuracyM() == null || p.accuracyM() <= 200;
    }

    /** Nightly: points older than the retention days are deleted. */
    @Transactional
    public int purge() {
        int days = settings.tracking().retentionDays();
        int n = jdbc.sql("DELETE FROM location_point WHERE recorded_at < :before")
                .param("before", Timestamp.from(clock.instant().minus(Duration.ofDays(days)))).update();
        if (n > 0) {
            log.info("Deleted {} location points older than {} days", n, days);
        }
        return n;
    }

    /**
     * Every 15 minutes in tracking time: a phone that sent points today but nothing for 3 intervals (at least 45 min)
     * → one alert to Admins and the Super Admin per gap ("phone off or location blocked").
     */
    @Transactional
    public int gapAlerts() {
        return gapAlerts(clock.instant());
    }

    /** {@code now} is the server time (a parameter only so tests can use a fixed time). */
    @Transactional
    public int gapAlerts(Instant now) {
        TrackingSettings t = settings.tracking();
        if (!t.enabled()) {
            return 0;
        }
        Instant dayStart = now.atZone(BusinessTime.IST).toLocalDate().atStartOfDay(BusinessTime.IST).toInstant();
        long limit = Math.max(45, t.intervalMin() * 3L);
        List<Map<String, Object>> last = jdbc.sql("""
                SELECT user_id, max(recorded_at) AS last FROM location_point
                WHERE recorded_at >= :day AND source = 'BACKGROUND' GROUP BY user_id
                """).param("day", Timestamp.from(dayStart)).query().listOfRows();
        List<UUID> admins = null;
        int sent = 0;
        for (Map<String, Object> row : last) {
            UUID user = (UUID) row.get("user_id");
            Instant at = ((Timestamp) row.get("last")).toInstant();
            if (Duration.between(at, now).toMinutes() < limit || !allowed(user, now, t)) {
                continue;
            }
            if (admins == null) {
                admins = identity.usersWithRoles(Set.of("ADMIN", "SUPER_ADMIN")).stream().map(UserSummary::id).toList();
            }
            String name = identity.findUser(user).map(UserSummary::name).orElse("A staff member");
            long min = Duration.between(at, now).toMinutes();
            alerts.send(NotificationEvent.TRACKING_GAP, admins, "No location from " + name,
                    "No location for " + (min / 60 > 0 ? (min / 60) + " h " : "") + (min % 60) + " min. The phone may be off, or location is blocked.",
                    "/attendance?tab=today", "LOCATION_ROUTE", user, "TRACK_GAP:" + user + ":" + at.getEpochSecond());
            sent++;
        }
        return sent;
    }

    static double distanceM(BigDecimal lat1, BigDecimal lng1, BigDecimal lat2, BigDecimal lng2) {
        double p1 = Math.toRadians(lat1.doubleValue());
        double p2 = Math.toRadians(lat2.doubleValue());
        double dp = p2 - p1;
        double dl = Math.toRadians(lng2.doubleValue() - lng1.doubleValue());
        double a = Math.sin(dp / 2) * Math.sin(dp / 2) + Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2) * Math.sin(dl / 2);
        return 2 * 6_371_000 * Math.asin(Math.min(1, Math.sqrt(a)));
    }
}
