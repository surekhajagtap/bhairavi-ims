package in.bhairavi.app.notification.application;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import in.bhairavi.app.identity.IdentityFacade;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sends the outbox every 30 s (TRD 6.6). A failure is retried after 1, 5, 15 and 60 minutes; after that the row is
 * FAILED (the in-app alert is still there). Rows are claimed with FOR UPDATE SKIP LOCKED, so two API instances never
 * send the same row twice.
 */
@Component
public class NotificationDispatcher {

    static final List<Duration> BACKOFF = List.of(Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(15),
            Duration.ofMinutes(60));
    private static final Logger log = LoggerFactory.getLogger(NotificationDispatcher.class);

    private final JdbcClient jdbc;
    private final Map<NotificationService.Channel, ChannelSender> senders = new EnumMap<>(NotificationService.Channel.class);
    private final Clock clock;
    private final IdentityFacade identity;
    private final NotificationService notifications;

    NotificationDispatcher(JdbcClient jdbc, List<ChannelSender> senders, IdentityFacade identity, Clock clock,
            NotificationService notifications) {
        this.notifications = notifications;
        this.jdbc = jdbc;
        this.identity = identity;
        senders.forEach(s -> this.senders.put(s.channel(), s));
        this.clock = clock;
    }

    private record Row(UUID id, UUID notificationId, String channel, int attempts, UUID userId, String event,
            String title, String body, String link, String content) {
    }

    @Scheduled(fixedDelay = 30_000, initialDelay = 20_000)
    @SchedulerLock(name = "notification-dispatch", lockAtMostFor = "PT5M")
    void run() {
        dispatch(clock.instant());
    }

    /** Sends what is due at {@code now}; returns how many rows were handled. */
    @Transactional
    public int dispatch(Instant now) {
        List<Row> rows = jdbc.sql("""
                SELECT o.id, o.notification_id, o.channel, o.attempts, n.user_id, n.event, n.title, n.body, n.deep_link,
                       n.content
                FROM notification_outbox o
                JOIN notification n ON n.id = o.notification_id
                WHERE o.status = 'PENDING' AND o.next_try_at <= :now
                ORDER BY o.next_try_at
                LIMIT 50
                FOR UPDATE OF o SKIP LOCKED
                """)
                .param("now", Timestamp.from(now))
                .query((rs, i) -> new Row(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class), rs.getString(3),
                        rs.getInt(4), rs.getObject(5, UUID.class), rs.getString(6), rs.getString(7), rs.getString(8),
                        rs.getString(9), rs.getString(10)))
                .list();
        for (Row r : rows) {
            ChannelSender sender = senders.get(NotificationService.Channel.valueOf(r.channel()));
            try {
                var user = identity.findUser(r.userId()).orElse(null);
                ChannelSender.Result result = sender == null || user == null || !user.active() ? ChannelSender.Result.SKIPPED
                        : sender.send(new ChannelSender.Message(r.notificationId(), r.userId(), user.name(), user.email(),
                                r.event(), r.title(), r.body(), r.link(), alert(r)));
                jdbc.sql("UPDATE notification_outbox SET status = :s, attempts = attempts + 1, sent_at = :now WHERE id = :id")
                        .param("s", result.name()).param("now", Timestamp.from(now)).param("id", r.id()).update();
            } catch (Exception e) {
                int attempt = r.attempts() + 1;
                boolean giveUp = attempt > BACKOFF.size();
                String error = e.getClass().getSimpleName() + ": " + (e.getMessage() == null ? "" : e.getMessage());
                jdbc.sql("""
                        UPDATE notification_outbox SET attempts = :a, status = :s, next_try_at = :next, last_error = :err
                        WHERE id = :id
                        """)
                        .param("a", attempt).param("s", giveUp ? "FAILED" : "PENDING")
                        .param("next", Timestamp.from(giveUp ? now : now.plus(BACKOFF.get(attempt - 1))))
                        .param("err", error.length() > 500 ? error.substring(0, 500) : error)
                        .param("id", r.id()).update();
                log.warn("Alert {} by {} failed (attempt {}): {}", r.notificationId(), r.channel(), attempt, error);
            }
        }
        return rows.size();
    }

    private in.bhairavi.app.notification.Alert alert(Row r) {
        NotificationService.Content c = notifications.content(r.content());
        return c == null ? in.bhairavi.app.notification.Alert.of(r.title(), r.body(), r.link())
                : new in.bhairavi.app.notification.Alert(r.title(), c.message(), c.lines(), c.totalPaise(), r.link());
    }
}
