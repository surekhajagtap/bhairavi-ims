package in.bhairavi.app.notification.api;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import in.bhairavi.app.notification.NotificationEvent;
import in.bhairavi.app.notification.application.NotificationService;

final class NotificationDtos {

    private NotificationDtos() {
    }

    record NotificationList(long unread, List<NotificationService.AlertItem> items) {
    }

    record ReadRequest(List<UUID> ids) {
    }

    record ReadResult(int marked) {
    }

    record PrefDto(@NotNull NotificationEvent event, String label, boolean critical,
            @NotNull Map<NotificationService.Channel, Boolean> channels) {

        static PrefDto of(NotificationService.Pref p) {
            return new PrefDto(p.event(), p.event().label(), p.event().critical(), p.channels());
        }
    }

    /** A change: event and the channels to switch on or off (others unchanged). */
    record PrefChange(@NotNull NotificationEvent event, @NotNull Map<NotificationService.Channel, Boolean> channels) {

        NotificationService.Pref toPref() {
            return new NotificationService.Pref(event, channels);
        }
    }

    record PrefsRequest(@NotNull List<@Valid PrefChange> prefs) {
    }

    record EmailEventDto(NotificationEvent event, String label, boolean enabled) {
    }

    record EmailEventsRequest(@NotNull Map<NotificationEvent, Boolean> events) {
    }

    record DeviceRequest(@NotBlank @Size(max = 400) String token, @Size(max = 10) String platform) {
    }

    record WebPushKeys(@NotBlank @Size(max = 200) String p256dh, @NotBlank @Size(max = 100) String auth) {
    }

    record WebPushSubscribeRequest(@NotBlank @Size(max = 1000) String endpoint, @NotNull @Valid WebPushKeys keys) {
    }

    record WebPushKey(String publicKey) {
    }

    record Unread(long unread, Instant at) {
    }
}
