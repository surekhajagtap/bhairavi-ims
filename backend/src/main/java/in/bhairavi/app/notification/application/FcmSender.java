package in.bhairavi.app.notification.application;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Android push (NTF-01): sends to every phone the user registered; a phone whose token Firebase rejects as gone is
 * removed (TRD 6.6 "dead tokens removed"). Off until FCM is switched on and configured.
 */
@Component
class FcmSender implements ChannelSender {

    private static final Logger log = LoggerFactory.getLogger(FcmSender.class);

    private final NotificationProperties props;
    private final JdbcClient jdbc;
    private final ObjectProvider<PushGateway> gateway;

    FcmSender(NotificationProperties props, JdbcClient jdbc, ObjectProvider<PushGateway> gateway) {
        this.props = props;
        this.jdbc = jdbc;
        this.gateway = gateway;
    }

    @Override
    public NotificationService.Channel channel() {
        return NotificationService.Channel.PUSH;
    }

    @Override
    public Result send(Message m) throws Exception {
        PushGateway g = gateway.getIfAvailable();
        if (!props.fcm().enabled() || g == null) {
            return Result.SKIPPED;
        }
        List<String> tokens = jdbc.sql("SELECT token FROM device_token WHERE user_id = :u").param("u", m.userId())
                .query(String.class).list();
        if (tokens.isEmpty()) {
            return Result.SKIPPED;
        }
        int sent = 0;
        Exception last = null;
        for (String token : tokens) {
            try {
                g.send(token, m.title(), m.body() == null ? "" : m.body(), m.link(), m.notificationId().toString());
                sent++;
            } catch (PushGateway.DeadTokenException e) {
                jdbc.sql("DELETE FROM device_token WHERE token = :t").param("t", token).update();
                log.info("Removed a phone that no longer takes alerts (user {})", m.userId());
            } catch (Exception e) {
                last = e;
            }
        }
        if (sent == 0 && last != null) {
            throw last; // retried by the dispatcher (1, 5, 15, 60 min)
        }
        return sent > 0 ? Result.SENT : Result.SKIPPED;
    }
}
