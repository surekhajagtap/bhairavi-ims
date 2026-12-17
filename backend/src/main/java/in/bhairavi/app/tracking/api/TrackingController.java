package in.bhairavi.app.tracking.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import in.bhairavi.app.shared.security.CurrentUser;
import in.bhairavi.app.tracking.application.TrackingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/tracking")
@Tag(name = "Location tracking")
class TrackingController {

    record PointRequest(@NotNull Instant recordedAt, @NotNull @DecimalMin("-90") @DecimalMax("90") BigDecimal lat,
            @NotNull @DecimalMin("-180") @DecimalMax("180") BigDecimal lng, Double accuracyM, Boolean mocked,
            @Pattern(regexp = "BACKGROUND|TASK_START|TASK_REACHED|TASK_DONE") String source, UUID taskId) {
    }

    record UploadRequest(@NotNull @Size(max = 500) List<@Valid PointRequest> points) {
    }

    record ConsentRequest(@Size(max = 20) String version) {
    }

    private final TrackingService tracking;

    TrackingController(TrackingService tracking) {
        this.tracking = tracking;
    }

    @Operation(summary = "For the phone: is tracking on now, how often, consent needed?")
    @GetMapping("/config")
    @PreAuthorize("hasAuthority('ATTENDANCE:MARK')")
    TrackingService.Config config() {
        return tracking.config(CurrentUser.require());
    }

    @Operation(summary = "The person agrees to location sharing (DPDP Act); logged")
    @PostMapping("/consent")
    @PreAuthorize("hasAuthority('ATTENDANCE:MARK')")
    ResponseEntity<Void> consent(@Valid @RequestBody(required = false) ConsentRequest r) {
        tracking.consent(CurrentUser.require(), r == null ? null : r.version());
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "The person withdraws consent; tracking stops")
    @DeleteMapping("/consent")
    @PreAuthorize("hasAuthority('ATTENDANCE:MARK')")
    ResponseEntity<Void> withdraw() {
        tracking.withdraw(CurrentUser.require());
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Upload queued points (up to 500); points outside the allowed time are not kept")
    @PostMapping("/points")
    @PreAuthorize("hasAuthority('ATTENDANCE:MARK')")
    TrackingService.UploadResult upload(@Valid @RequestBody UploadRequest r) {
        return tracking.upload(CurrentUser.require(), r.points().stream().map(p -> new TrackingService.Point(p.recordedAt(),
                p.lat(), p.lng(), p.accuracyM(), Boolean.TRUE.equals(p.mocked()), p.source(), p.taskId())).toList());
    }

    @Operation(summary = "Route of one person on one day (Admin / Super Admin); the view is logged")
    @GetMapping("/route")
    @PreAuthorize("hasAuthority('LOCATION:VIEW')")
    TrackingService.Route route(@RequestParam UUID userId, @RequestParam LocalDate date) {
        return tracking.route(CurrentUser.require(), userId, date);
    }
}
