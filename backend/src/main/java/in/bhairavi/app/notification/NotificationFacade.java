package in.bhairavi.app.notification;

import java.util.Collection;
import java.util.UUID;

/** Public API of the alerts module. */
public interface NotificationFacade {

    /**
     * One alert for some staff users, written in the caller's transaction (TRD 6.6). Inactive or unknown users are
     * skipped. With a {@code dedupeKey}, a user gets the alert only once (daily jobs may run again safely).
     */
    void send(NotificationEvent event, Collection<UUID> userIds, Alert alert, String entityType, UUID entityId,
            String dedupeKey);

    /** A short alert without item lines. */
    default void send(NotificationEvent event, Collection<UUID> userIds, String title, String message, String deepLink,
            String entityType, UUID entityId, String dedupeKey) {
        send(event, userIds, Alert.of(title, message, deepLink), entityType, entityId, dedupeKey);
    }

    /** Users holding a permission, e.g. approvers (INVESTMENT:ACTIVATE). */
    Collection<UUID> usersWithPermission(String permissionCode);
}
