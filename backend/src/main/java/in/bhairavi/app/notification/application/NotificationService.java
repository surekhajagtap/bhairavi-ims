package in.bhairavi.app.notification.application;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import in.bhairavi.app.identity.IdentityFacade;
import in.bhairavi.app.identity.UserSummary;
import in.bhairavi.app.notification.Alert;
import in.bhairavi.app.notification.NotificationEvent;
import in.bhairavi.app.notification.NotificationFacade;
import in.bhairavi.app.shared.error.ApiException;
import in.bhairavi.app.shared.id.UuidV7;
import in.bhairavi.app.shared.security.CurrentActor;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.databind.json.JsonMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Writes alerts (in-app row + one outbox row per extra channel the user gets) and serves the bell, preferences and
 * subscriptions. Plain JDBC: these are messages, not business records, so they are not in the activity log.
 */
@Service
public class NotificationService implements NotificationFacade {

    public enum Channel { EMAIL, WEB, PUSH }

    public static final String PREF_LOCKED = "NOTIFICATION_PREF_LOCKED";

    /**
     * A row of the bell list. {@code body} is the whole text as plain lines; {@code message}, {@code lines} and
     * {@code totalPaise} are the same content in parts, so the screen can show one item per line.
     */
    public record AlertItem(UUID id, String event, String title, String body, String message, List<AlertLine> lines,
            Long totalPaise, String deepLink, boolean critical, Instant createdAt, Instant readAt) {
    }

    /** One item of an alert (investor, detail, amount in paise, link). */
    public record AlertLine(String who, String detail, Long amountPaise, String link) {
    }

    /** Stored in notification.content. */
    public record Content(String message, List<Alert.Line> lines, Long totalPaise) {
    }

    /** A user's choice for one event: channel → on/off; critical events are always on. */
    public record Pref(NotificationEvent event, Map<Channel, Boolean> channels) {
    }

    private final JdbcClient jdbc;
    private final IdentityFacade identity;
    private final NotificationProperties props;
    private final Clock clock;
    private final JsonMapper json;

    NotificationService(JdbcClient jdbc, IdentityFacade identity, NotificationProperties props, Clock clock,
            JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
        this.identity = identity;
        this.props = props;
        this.clock = clock;
    }

    // ------------------------------------------------------------------------------------------ NotificationFacade

    @Override
    @Transactional
    public void send(NotificationEvent event, Collection<UUID> userIds, Alert alert, String entityType, UUID entityId,
            String dedupeKey) {
        boolean emailForEvent = emailEnabled(event);
        String title = cut(alert.title(), 200);
        String body = AlertText.plain(alert);
        String content = json.writeValueAsString(new Content(alert.message(), alert.lines(), alert.totalPaise()));
        for (UUID userId : new LinkedHashSet<>(userIds)) {
            Optional<UserSummary> user = identity.findUser(userId).filter(UserSummary::active);
            if (user.isEmpty()) {
                continue;
            }
            UUID id = UuidV7.next();
            int inserted = jdbc.sql("""
                    INSERT INTO notification (id, user_id, event, title, body, content, deep_link, entity_type,
                                              entity_id, dedupe_key, critical, created_at)
                    VALUES (:id, :user, :event, :title, :body, CAST(:content AS jsonb), :link, :etype, :eid, :dedupe,
                            :critical, :at)
                    ON CONFLICT (user_id, dedupe_key) WHERE dedupe_key IS NOT NULL DO NOTHING
                    """)
                    .param("id", id).param("user", userId).param("event", event.name()).param("title", title)
                    .param("body", body).param("content", content).param("link", alert.link()).param("etype", entityType).param("eid", entityId)
                    .param("dedupe", dedupeKey).param("critical", event.critical())
                    .param("at", Timestamp.from(clock.instant()))
                    .update();
            if (inserted == 0) {
                continue; // already sent to this user
            }
            Map<Channel, Boolean> prefs = prefsOf(userId).getOrDefault(event, Map.of());
            if (emailForEvent && user.get().email() != null && on(event, prefs, Channel.EMAIL)) {
                outbox(id, Channel.EMAIL);
            }
            if (props.webPush().enabled() && on(event, prefs, Channel.WEB) && hasWebSubscription(userId)) {
                outbox(id, Channel.WEB);
            }
            if (props.fcm().enabled() && on(event, prefs, Channel.PUSH) && hasDeviceToken(userId)) {
                outbox(id, Channel.PUSH);
            }
        }
    }

    @Override
    public Collection<UUID> usersWithPermission(String permissionCode) {
        return identity.usersWithPermission(permissionCode).stream().map(UserSummary::id).toList();
    }

    // ------------------------------------------------------------------------------------------ bell

    @Transactional(readOnly = true)
    public List<AlertItem> list(UUID userId, boolean unreadOnly, int limit) {
        return jdbc.sql("""
                SELECT id, event, title, body, content, deep_link, critical, created_at, read_at FROM notification
                WHERE user_id = :user AND (:all OR read_at IS NULL)
                ORDER BY created_at DESC LIMIT :limit
                """)
                .param("user", userId).param("all", !unreadOnly).param("limit", Math.min(Math.max(limit, 1), 200))
                .query((rs, n) -> item(rs.getObject("id", UUID.class), rs.getString("event"), rs.getString("title"),
                        rs.getString("body"), rs.getString("content"), rs.getString("deep_link"), rs.getBoolean("critical"),
                        rs.getTimestamp("created_at").toInstant(),
                        rs.getTimestamp("read_at") == null ? null : rs.getTimestamp("read_at").toInstant()))
                .list();
    }

    @Transactional(readOnly = true)
    public long unreadCount(UUID userId) {
        return jdbc.sql("SELECT count(*) FROM notification WHERE user_id = :user AND read_at IS NULL")
                .param("user", userId).query(Long.class).single();
    }

    /** Marks the given alerts (or all, when ids is empty) read for this user only. */
    @Transactional
    public int markRead(UUID userId, Collection<UUID> ids) {
        Timestamp now = Timestamp.from(clock.instant());
        if (ids == null || ids.isEmpty()) {
            return jdbc.sql("UPDATE notification SET read_at = :now WHERE user_id = :user AND read_at IS NULL")
                    .param("now", now).param("user", userId).update();
        }
        return jdbc.sql("UPDATE notification SET read_at = :now WHERE user_id = :user AND read_at IS NULL AND id IN (:ids)")
                .param("now", now).param("user", userId).param("ids", ids).update();
    }

    // ------------------------------------------------------------------------------------------ preferences

    @Transactional(readOnly = true)
    public List<Pref> prefs(UUID userId) {
        Map<NotificationEvent, Map<Channel, Boolean>> stored = prefsOf(userId);
        List<Pref> out = new ArrayList<>();
        for (NotificationEvent e : NotificationEvent.values()) {
            Map<Channel, Boolean> channels = new EnumMap<>(Channel.class);
            for (Channel c : Channel.values()) {
                channels.put(c, on(e, stored.getOrDefault(e, Map.of()), c));
            }
            out.add(new Pref(e, channels));
        }
        return out;
    }

    /** NTF-03: users choose channels per event; switching off a critical alert is refused. */
    @Transactional
    public void setPrefs(UUID userId, List<Pref> wanted) {
        for (Pref p : wanted) {
            for (Map.Entry<Channel, Boolean> c : p.channels().entrySet()) {
                if (p.event().critical() && !c.getValue()) {
                    throw ApiException.badRequest(PREF_LOCKED, "\"" + p.event().label() + "\" is important and cannot be switched off.");
                }
                jdbc.sql("""
                        INSERT INTO notification_pref (id, user_id, event, channel, enabled)
                        VALUES (:id, :user, :event, :channel, :enabled)
                        ON CONFLICT (user_id, event, channel) DO UPDATE SET enabled = EXCLUDED.enabled
                        """)
                        .param("id", UuidV7.next()).param("user", userId).param("event", p.event().name())
                        .param("channel", c.getKey().name()).param("enabled", c.getValue())
                        .update();
            }
        }
    }

    /** Super Admin: which events also go by email (NTF-03). */
    @Transactional(readOnly = true)
    public Map<NotificationEvent, Boolean> emailEvents() {
        Map<NotificationEvent, Boolean> out = new EnumMap<>(NotificationEvent.class);
        for (NotificationEvent e : NotificationEvent.values()) {
            out.put(e, emailEnabled(e));
        }
        return out;
    }

    @Transactional
    public void setEmailEvents(Map<NotificationEvent, Boolean> wanted) {
        wanted.forEach((event, enabled) -> jdbc.sql("""
                INSERT INTO notification_email_event (event, enabled, updated_at, updated_by)
                VALUES (:event, :enabled, :at, :by)
                ON CONFLICT (event) DO UPDATE SET enabled = EXCLUDED.enabled, updated_at = EXCLUDED.updated_at,
                                                  updated_by = EXCLUDED.updated_by
                """)
                .param("event", event.name()).param("enabled", enabled).param("at", Timestamp.from(clock.instant()))
                .param("by", CurrentActor.userId().orElse(null))
                .update());
    }

    // ------------------------------------------------------------------------------------------ subscriptions

    @Transactional
    public void registerDevice(UUID userId, String token, String platform) {
        jdbc.sql("""
                INSERT INTO device_token (id, user_id, token, platform, created_at, last_seen_at)
                VALUES (:id, :user, :token, :platform, :at, :at)
                ON CONFLICT (token) DO UPDATE SET user_id = EXCLUDED.user_id, last_seen_at = EXCLUDED.last_seen_at
                """)
                .param("id", UuidV7.next()).param("user", userId).param("token", token).param("platform", platform)
                .param("at", Timestamp.from(clock.instant()))
                .update();
    }

    @Transactional
    public void subscribeWebPush(UUID userId, String endpoint, String p256dh, String auth) {
        jdbc.sql("""
                INSERT INTO web_push_subscription (id, user_id, endpoint, p256dh, auth, created_at)
                VALUES (:id, :user, :endpoint, :p256dh, :auth, :at)
                ON CONFLICT (endpoint) DO UPDATE SET user_id = EXCLUDED.user_id, p256dh = EXCLUDED.p256dh,
                                                     auth = EXCLUDED.auth
                """)
                .param("id", UuidV7.next()).param("user", userId).param("endpoint", endpoint).param("p256dh", p256dh)
                .param("auth", auth).param("at", Timestamp.from(clock.instant()))
                .update();
    }

    public Optional<String> webPushPublicKey() {
        return props.webPush().enabled() ? Optional.of(props.webPush().publicKey()) : Optional.empty();
    }

    // ------------------------------------------------------------------------------------------ helpers

    private static boolean on(NotificationEvent e, Map<Channel, Boolean> prefs, Channel c) {
        return e.critical() || prefs.getOrDefault(c, true);
    }

    private boolean emailEnabled(NotificationEvent e) {
        return jdbc.sql("SELECT enabled FROM notification_email_event WHERE event = :event")
                .param("event", e.name()).query(Boolean.class).optional().orElse(true);
    }

    private Map<NotificationEvent, Map<Channel, Boolean>> prefsOf(UUID userId) {
        Map<NotificationEvent, Map<Channel, Boolean>> out = new HashMap<>();
        jdbc.sql("SELECT event, channel, enabled FROM notification_pref WHERE user_id = :user")
                .param("user", userId)
                .query((rs, n) -> {
                    try {
                        out.computeIfAbsent(NotificationEvent.valueOf(rs.getString("event")), k -> new EnumMap<>(Channel.class))
                                .put(Channel.valueOf(rs.getString("channel")), rs.getBoolean("enabled"));
                    } catch (IllegalArgumentException ignored) {
                        // event removed from the catalogue
                    }
                    return null;
                })
                .list();
        return out;
    }

    private boolean hasWebSubscription(UUID userId) {
        return jdbc.sql("SELECT count(*) FROM web_push_subscription WHERE user_id = :user").param("user", userId)
                .query(Long.class).single() > 0;
    }

    private boolean hasDeviceToken(UUID userId) {
        return jdbc.sql("SELECT count(*) FROM device_token WHERE user_id = :user").param("user", userId)
                .query(Long.class).single() > 0;
    }

    private void outbox(UUID notificationId, Channel channel) {
        jdbc.sql("""
                INSERT INTO notification_outbox (id, notification_id, channel, status, attempts, next_try_at, created_at)
                VALUES (:id, :n, :channel, 'PENDING', 0, :at, :at)
                """)
                .param("id", UuidV7.next()).param("n", notificationId).param("channel", channel.name())
                .param("at", Timestamp.from(clock.instant()))
                .update();
    }

    // ------------------------------------------------------------------------------------------ content

    Content content(String stored) {
        return stored == null ? null : json.readValue(stored, Content.class);
    }

    private AlertItem item(UUID id, String event, String title, String body, String stored, String link,
            boolean critical, Instant createdAt, Instant readAt) {
        Content c = content(stored);
        List<AlertLine> lines = c == null ? List.of()
                : c.lines().stream().map(l -> new AlertLine(l.who(), l.detail(), l.amountPaise(), l.link())).toList();
        return new AlertItem(id, event, title, body, c == null ? body : c.message(), lines,
                c == null ? null : c.totalPaise(), link, critical, createdAt, readAt);
    }

    private static String cut(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }
}
