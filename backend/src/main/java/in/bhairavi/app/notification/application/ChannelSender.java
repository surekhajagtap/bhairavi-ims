package in.bhairavi.app.notification.application;

import java.util.UUID;

/** Sends one alert on one channel. Throw to retry later; return SKIPPED when there is nothing to send to. */
interface ChannelSender {

    enum Result { SENT, SKIPPED }

    NotificationService.Channel channel();

    Result send(Message message) throws Exception;

    /** What a sender needs: the alert and its recipient. {@code body} is the alert as plain lines. */
    record Message(UUID notificationId, UUID userId, String name, String email, String event, String title, String body,
            String link, in.bhairavi.app.notification.Alert alert) {
    }
}
