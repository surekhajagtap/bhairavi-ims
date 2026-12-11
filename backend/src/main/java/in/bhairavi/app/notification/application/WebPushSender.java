package in.bhairavi.app.notification.application;

import java.security.Security;
import java.util.List;
import java.util.Map;

import nl.martijndwars.webpush.Notification;
import nl.martijndwars.webpush.PushService;
import org.apache.http.HttpResponse;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Desktop pop-ups through Web Push with VAPID keys (TRD 6.6). Sends to every browser the user subscribed; a
 * subscription the browser has dropped (404 / 410) is removed. Off until VAPID keys are configured.
 */
@Component
class WebPushSender implements ChannelSender {

    private final NotificationProperties props;
    private final JdbcClient jdbc;
    private final JsonMapper json;
    private volatile PushService push;

    WebPushSender(NotificationProperties props, JdbcClient jdbc, JsonMapper json) {
        this.props = props;
        this.jdbc = jdbc;
        this.json = json;
    }

    @Override
    public NotificationService.Channel channel() {
        return NotificationService.Channel.WEB;
    }

    private record Subscription(String endpoint, String p256dh, String auth) {
    }

    @Override
    public Result send(Message m) throws Exception {
        if (!props.webPush().enabled()) {
            return Result.SKIPPED;
        }
        List<Subscription> subs = jdbc.sql("SELECT endpoint, p256dh, auth FROM web_push_subscription WHERE user_id = :u")
                .param("u", m.userId())
                .query((rs, n) -> new Subscription(rs.getString(1), rs.getString(2), rs.getString(3))).list();
        if (subs.isEmpty()) {
            return Result.SKIPPED;
        }
        byte[] payload = json.writeValueAsBytes(Map.of("title", m.title(), "body", m.body() == null ? "" : m.body(),
                "link", m.link() == null ? "/" : m.link(), "tag", m.notificationId().toString()));
        Exception last = null;
        int sent = 0;
        for (Subscription s : subs) {
            try {
                HttpResponse res = service().send(new Notification(s.endpoint(), s.p256dh(), s.auth(), payload));
                int code = res.getStatusLine().getStatusCode();
                if (code == 404 || code == 410) {
                    jdbc.sql("DELETE FROM web_push_subscription WHERE endpoint = :e").param("e", s.endpoint()).update();
                } else if (code >= 400) {
                    last = new IllegalStateException("Web push returned " + code);
                } else {
                    sent++;
                }
            } catch (Exception e) {
                last = e;
            }
        }
        if (sent == 0 && last != null) {
            throw last;
        }
        return sent > 0 ? Result.SENT : Result.SKIPPED;
    }

    private PushService service() throws Exception {
        if (push == null) {
            synchronized (this) {
                if (push == null) {
                    if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
                        Security.addProvider(new BouncyCastleProvider());
                    }
                    String subject = props.webPush().subject() == null ? "mailto:" + props.mailFrom() : props.webPush().subject();
                    push = new PushService(props.webPush().publicKey(), props.webPush().privateKey(), subject);
                }
            }
        }
        return push;
    }
}
