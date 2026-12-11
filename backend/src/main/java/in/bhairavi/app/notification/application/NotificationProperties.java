package in.bhairavi.app.notification.application;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Alert channels. Web Push needs VAPID keys (VAPID_PUBLIC_KEY / VAPID_PRIVATE_KEY, generate once); Android push needs
 * the Firebase project (FCM). Each channel stays off until configured; in-app and email always work.
 *
 * @param webBaseUrl link base for emails, e.g. https://app.example.in
 */
@ConfigurationProperties("bhairavi.notifications")
public record NotificationProperties(String mailFrom, String webBaseUrl, WebPush webPush, Fcm fcm) {

    public record WebPush(String publicKey, String privateKey, String subject) {
        public boolean enabled() {
            return publicKey != null && !publicKey.isBlank() && privateKey != null && !privateKey.isBlank();
        }
    }

    public record Fcm(boolean enabled) {
    }

    public NotificationProperties {
        webPush = webPush == null ? new WebPush(null, null, null) : webPush;
        fcm = fcm == null ? new Fcm(false) : fcm;
    }
}
