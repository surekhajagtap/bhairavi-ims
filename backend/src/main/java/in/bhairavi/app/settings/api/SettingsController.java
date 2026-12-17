package in.bhairavi.app.settings.api;

import java.math.RoundingMode;
import java.net.URI;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import in.bhairavi.app.settings.FirmProfile;
import in.bhairavi.app.settings.OfficeSettings;
import in.bhairavi.app.settings.api.SettingsDtos.FirmRequest;
import in.bhairavi.app.settings.api.SettingsDtos.HolidayRequest;
import in.bhairavi.app.settings.api.SettingsDtos.HolidayResponse;
import in.bhairavi.app.settings.api.SettingsDtos.OfficeRequest;
import in.bhairavi.app.settings.application.SettingsService;
import in.bhairavi.app.shared.time.BusinessTime;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Settings: view with SETTINGS:VIEW, change with SETTINGS:EDIT (Super Admin only, PRD section 2). */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Settings")
class SettingsController {

    private final SettingsService settings;
    private final Clock clock;

    SettingsController(SettingsService settings, Clock clock) {
        this.settings = settings;
        this.clock = clock;
    }

    @GetMapping("/settings/firm")
    @PreAuthorize("hasAuthority('SETTINGS:VIEW')")
    FirmProfile firm() {
        return settings.firm();
    }

    @Operation(summary = "Firm name, address, registration no., logo / stamp / signature images (upload via /files)")
    @PutMapping("/settings/firm")
    @PreAuthorize("hasAuthority('SETTINGS:EDIT')")
    FirmProfile updateFirm(@Valid @RequestBody FirmRequest r) {
        return settings.updateFirm(new SettingsService.FirmUpdate(r.name(), r.address(), r.phone(),
                r.registrationNo(), r.logoFileId(), r.stampFileId(), r.signatureFileId(), r.proprietorName(),
                r.proprietorNameMr(), r.proprietorMobile()));
    }

    record TrackingRequest(boolean enabled, @jakarta.validation.constraints.NotBlank String mode,
            @jakarta.validation.constraints.Min(5) @jakarta.validation.constraints.Max(120) int intervalMin,
            @jakarta.validation.constraints.Min(7) @jakarta.validation.constraints.Max(400) int retentionDays) {
    }

    @Operation(summary = "Location tracking of staff phones: on / off, when (WORK_HOURS or ALWAYS), how often, how long kept")
    @GetMapping("/settings/tracking")
    @PreAuthorize("hasAuthority('SETTINGS:VIEW')")
    in.bhairavi.app.settings.TrackingSettings tracking() {
        return settings.tracking();
    }

    @PutMapping("/settings/tracking")
    @PreAuthorize("hasAuthority('SETTINGS:EDIT')")
    in.bhairavi.app.settings.TrackingSettings updateTracking(@Valid @RequestBody TrackingRequest r) {
        return settings.updateTracking(r.enabled(), r.mode(), r.intervalMin(), r.retentionDays());
    }

    @GetMapping("/settings/office")
    @PreAuthorize("hasAuthority('SETTINGS:VIEW')")
    OfficeSettings office() {
        return settings.office();
    }

    @Operation(summary = "Office location + radius, hours, grace, weekly off (ATT-01); alert lead days and morning time (NTF-03)")
    @PutMapping("/settings/office")
    @PreAuthorize("hasAuthority('SETTINGS:EDIT')")
    OfficeSettings updateOffice(@Valid @RequestBody OfficeRequest r) {
        return settings.updateOffice(new SettingsService.OfficeUpdate(
                r.officeLat().setScale(6, RoundingMode.HALF_UP), r.officeLng().setScale(6, RoundingMode.HALF_UP),
                r.radiusM(), r.officeStart(), r.officeEnd(), r.graceMin(), r.weeklyOff(), r.alertLeadDays(),
                r.morningAlertTime()));
    }

    @Operation(summary = "Holidays of a calendar year (default: this year in IST)")
    @GetMapping("/holidays")
    @PreAuthorize("hasAuthority('SETTINGS:VIEW')")
    List<HolidayResponse> holidays(@RequestParam(required = false) Integer year) {
        int y = year == null ? BusinessTime.today(clock).getYear() : year;
        return settings.holidays(LocalDate.of(y, 1, 1), LocalDate.of(y, 12, 31)).stream()
                .map(HolidayResponse::of).toList();
    }

    @PostMapping("/holidays")
    @PreAuthorize("hasAuthority('SETTINGS:EDIT')")
    ResponseEntity<HolidayResponse> addHoliday(@Valid @RequestBody HolidayRequest r) {
        HolidayResponse h = HolidayResponse.of(settings.addHoliday(r.date(), r.name()));
        return ResponseEntity.created(URI.create("/api/v1/holidays/" + h.id())).body(h);
    }

    @DeleteMapping("/holidays/{id}")
    @PreAuthorize("hasAuthority('SETTINGS:EDIT')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteHoliday(@PathVariable UUID id) {
        settings.deleteHoliday(id);
    }
}
