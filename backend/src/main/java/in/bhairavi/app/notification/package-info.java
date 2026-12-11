/**
 * Alerts (PRD 4.9, TRD 6.6): in-app bell, email, desktop Web Push and Android push through an outbox with retries.
 * Other modules call {@link in.bhairavi.app.notification.NotificationFacade} with staff user ids only, so
 * investors never receive messages (NTF-04).
 */
@org.springframework.modulith.ApplicationModule(displayName = "Alerts")
package in.bhairavi.app.notification;
