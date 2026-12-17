package in.bhairavi.app.notification.application;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.AndroidConfig;
import com.google.firebase.messaging.AndroidNotification;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.MessagingErrorCode;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;

/**
 * Firebase Cloud Messaging (TRD 6.6). Created only when {@code bhairavi.notifications.fcm.credentials-file} is set
 * (the service-account JSON kept on the server, never in git).
 */
@Component
@ConditionalOnExpression("!'${bhairavi.notifications.fcm.credentials-file:}'.isBlank()")
class FirebasePushGateway implements PushGateway {

    private final FirebaseMessaging messaging;

    FirebasePushGateway(NotificationProperties props) throws IOException {
        try (InputStream in = new FileInputStream(props.fcm().credentialsFile())) {
            FirebaseOptions options = FirebaseOptions.builder().setCredentials(GoogleCredentials.fromStream(in)).build();
            FirebaseApp app = FirebaseApp.getApps().isEmpty() ? FirebaseApp.initializeApp(options)
                    : FirebaseApp.getInstance();
            this.messaging = FirebaseMessaging.getInstance(app);
        }
    }

    @Override
    public void send(String token, String title, String body, String link, String tag) throws Exception {
        com.google.firebase.messaging.Message message = com.google.firebase.messaging.Message.builder()
                .setToken(token)
                .putData("link", link == null ? "/" : link)
                .setAndroidConfig(AndroidConfig.builder()
                        .setPriority(AndroidConfig.Priority.HIGH)
                        .setNotification(AndroidNotification.builder().setTitle(title).setBody(body).setTag(tag)
                                .setChannelId("alerts").build())
                        .build())
                .build();
        try {
            messaging.send(message);
        } catch (FirebaseMessagingException e) {
            if (e.getMessagingErrorCode() == MessagingErrorCode.UNREGISTERED
                    || e.getMessagingErrorCode() == MessagingErrorCode.INVALID_ARGUMENT) {
                throw new DeadTokenException(e.getMessage());
            }
            throw e;
        }
    }
}
