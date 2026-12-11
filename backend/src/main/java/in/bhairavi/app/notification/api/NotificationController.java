package in.bhairavi.app.notification.api;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;

import jakarta.validation.Valid;

import in.bhairavi.app.notification.api.NotificationDtos.DeviceRequest;
import in.bhairavi.app.notification.api.NotificationDtos.EmailEventDto;
import in.bhairavi.app.notification.api.NotificationDtos.EmailEventsRequest;
import in.bhairavi.app.notification.api.NotificationDtos.NotificationList;
import in.bhairavi.app.notification.api.NotificationDtos.PrefDto;
import in.bhairavi.app.notification.api.NotificationDtos.PrefsRequest;
import in.bhairavi.app.notification.api.NotificationDtos.ReadRequest;
import in.bhairavi.app.notification.api.NotificationDtos.ReadResult;
import in.bhairavi.app.notification.api.NotificationDtos.Unread;
import in.bhairavi.app.notification.api.NotificationDtos.WebPushKey;
import in.bhairavi.app.notification.api.NotificationDtos.WebPushSubscribeRequest;
import in.bhairavi.app.notification.application.NotificationService;
import in.bhairavi.app.shared.error.ApiException;
import in.bhairavi.app.shared.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Alerts")
class NotificationController {

    private final NotificationService notifications;

    NotificationController(NotificationService notifications) {
        this.notifications = notifications;
    }

    @Operation(summary = "My alerts, newest first, with the unread count (NTF-01 bell)")
    @GetMapping("/notifications")
    @PreAuthorize("hasAuthority('NOTIFICATION:VIEW')")
    NotificationList list(@RequestParam(defaultValue = "false") boolean unreadOnly,
            @RequestParam(defaultValue = "30") int limit) {
        var me = CurrentUser.require().userId();
        return new NotificationList(notifications.unreadCount(me), notifications.list(me, unreadOnly, limit));
    }

    @Operation(summary = "Unread count only (polled by the bell)")
    @GetMapping("/notifications/unread-count")
    @PreAuthorize("hasAuthority('NOTIFICATION:VIEW')")
    Unread unread() {
        return new Unread(notifications.unreadCount(CurrentUser.require().userId()), Instant.now());
    }

    @Operation(summary = "Mark some (ids) or all (no ids) of my alerts read")
    @PostMapping("/notifications/read")
    @PreAuthorize("hasAuthority('NOTIFICATION:VIEW')")
    ReadResult read(@RequestBody(required = false) ReadRequest req) {
        return new ReadResult(notifications.markRead(CurrentUser.require().userId(), req == null ? List.of() : req.ids()));
    }

    @Operation(summary = "My alert channels per event; important alerts are always on (NTF-03)")
    @GetMapping("/notification-prefs")
    @PreAuthorize("hasAuthority('NOTIFICATION:VIEW')")
    List<PrefDto> prefs() {
        return notifications.prefs(CurrentUser.require().userId()).stream().map(PrefDto::of).toList();
    }

    @PutMapping("/notification-prefs")
    @PreAuthorize("hasAuthority('NOTIFICATION:VIEW')")
    List<PrefDto> setPrefs(@Valid @RequestBody PrefsRequest req) {
        notifications.setPrefs(CurrentUser.require().userId(), req.prefs().stream().map(NotificationDtos.PrefChange::toPref).toList());
        return prefs();
    }

    @Operation(summary = "Super Admin: which alerts also go by email (NTF-03)")
    @GetMapping("/notification-settings/email-events")
    @PreAuthorize("hasAuthority('SETTINGS:EDIT')")
    List<EmailEventDto> emailEvents() {
        return notifications.emailEvents().entrySet().stream()
                .map(e -> new EmailEventDto(e.getKey(), e.getKey().label(), e.getValue())).toList();
    }

    @PutMapping("/notification-settings/email-events")
    @PreAuthorize("hasAuthority('SETTINGS:EDIT')")
    List<EmailEventDto> setEmailEvents(@Valid @RequestBody EmailEventsRequest req) {
        notifications.setEmailEvents(req.events());
        return emailEvents();
    }

    @Operation(summary = "Register this phone for Android push (FCM token)")
    @PostMapping("/devices")
    @PreAuthorize("hasAuthority('NOTIFICATION:VIEW')")
    ResponseEntity<Void> device(@Valid @RequestBody DeviceRequest req) {
        String platform = req.platform() == null ? "ANDROID" : req.platform().toUpperCase();
        if (Arrays.stream(new String[] {"ANDROID", "IOS"}).noneMatch(platform::equals)) {
            throw ApiException.badRequest("PLATFORM_INVALID", "Platform must be ANDROID.");
        }
        notifications.registerDevice(CurrentUser.require().userId(), req.token(), platform);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Public VAPID key for desktop pop-ups; 404 WEB_PUSH_DISABLED until configured")
    @GetMapping("/web-push/key")
    @PreAuthorize("hasAuthority('NOTIFICATION:VIEW')")
    WebPushKey webPushKey() {
        return notifications.webPushPublicKey().map(WebPushKey::new).orElseThrow(() ->
                ApiException.notFound("WEB_PUSH_DISABLED", "Desktop pop-ups are not set up on this server yet."));
    }

    @Operation(summary = "Save this browser's push subscription (desktop pop-ups)")
    @PostMapping("/web-push/subscribe")
    @PreAuthorize("hasAuthority('NOTIFICATION:VIEW')")
    ResponseEntity<Void> subscribe(@Valid @RequestBody WebPushSubscribeRequest req) {
        notifications.subscribeWebPush(CurrentUser.require().userId(), req.endpoint(), req.keys().p256dh(), req.keys().auth());
        return ResponseEntity.noContent().build();
    }
}
