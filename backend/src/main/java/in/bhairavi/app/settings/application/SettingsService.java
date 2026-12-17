package in.bhairavi.app.settings.application;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import in.bhairavi.app.files.FileInfo;
import in.bhairavi.app.files.FilesFacade;
import in.bhairavi.app.settings.FirmProfile;
import in.bhairavi.app.settings.OfficeSettings;
import in.bhairavi.app.settings.SettingsFacade;
import in.bhairavi.app.settings.domain.FirmSettings;
import in.bhairavi.app.settings.domain.Holiday;
import in.bhairavi.app.settings.infra.FirmSettingsRepository;
import in.bhairavi.app.settings.infra.HolidayRepository;
import in.bhairavi.app.shared.error.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SettingsService implements SettingsFacade {

    public static final String SETTINGS_FILE_INVALID = "SETTINGS_FILE_INVALID";
    public static final String OFFICE_HOURS_INVALID = "OFFICE_HOURS_INVALID";
    public static final String WEEKLY_OFF_INVALID = "WEEKLY_OFF_INVALID";
    public static final String HOLIDAY_EXISTS = "HOLIDAY_EXISTS";
    public static final String HOLIDAY_NOT_FOUND = "HOLIDAY_NOT_FOUND";

    public record FirmUpdate(String name, String address, String phone, String registrationNo, UUID logoFileId,
            UUID stampFileId, UUID signatureFileId, String proprietorName, String proprietorNameMr,
            String proprietorMobile) {
    }

    public record OfficeUpdate(BigDecimal officeLat, BigDecimal officeLng, int radiusM, LocalTime officeStart,
            LocalTime officeEnd, int graceMin, Set<DayOfWeek> weeklyOff, int alertLeadDays,
            LocalTime morningAlertTime) {
    }

    private final FirmSettingsRepository settings;
    private final HolidayRepository holidays;
    private final FilesFacade files;
    private final Clock clock;

    SettingsService(FirmSettingsRepository settings, HolidayRepository holidays, FilesFacade files, Clock clock) {
        this.settings = settings;
        this.holidays = holidays;
        this.files = files;
        this.clock = clock;
    }

    /** Creates the single settings row on first start. */
    @Transactional
    public void ensureExists() {
        if (settings.findSingleton().isEmpty()) {
            settings.save(FirmSettings.initial());
        }
    }

    @Override
    @Transactional(readOnly = true)
    public in.bhairavi.app.settings.TrackingSettings tracking() {
        FirmSettings s = row();
        return new in.bhairavi.app.settings.TrackingSettings(s.isTrackingEnabled(), s.getTrackingMode(),
                s.getTrackingIntervalMin(), s.getTrackingRetentionDays());
    }

    @Transactional
    public in.bhairavi.app.settings.TrackingSettings updateTracking(boolean enabled, String mode, int intervalMin,
            int retentionDays) {
        if (!"WORK_HOURS".equals(mode)) { // owner, 16 Dec 2026: working time only, when present
            throw ApiException.badRequest("TRACKING_MODE_INVALID", "Location is shared only in working time.");
        }
        if (intervalMin < 5 || intervalMin > 120 || retentionDays < 7 || retentionDays > 400) {
            throw ApiException.badRequest("TRACKING_VALUE_INVALID", "Every 5 to 120 minutes; keep for 7 to 400 days.");
        }
        row().updateTracking(enabled, mode, intervalMin, retentionDays);
        return tracking();
    }

    @Override
    @Transactional(readOnly = true)
    public FirmProfile firm() {
        FirmSettings s = row();
        return new FirmProfile(s.getName(), s.getAddress(), s.getPhone(), s.getRegistrationNo(), s.getLogoFileId(),
                s.getStampFileId(), s.getSignatureFileId(), s.getProprietorName(), s.getProprietorNameMr(),
                s.getProprietorMobile());
    }

    @Override
    @Transactional(readOnly = true)
    public OfficeSettings office() {
        FirmSettings s = row();
        return new OfficeSettings(s.getOfficeLat(), s.getOfficeLng(), s.getRadiusM(), s.getOfficeStart(),
                s.getOfficeEnd(), s.getGraceMin(), s.weeklyOffDays(), s.getAlertLeadDays(), s.getMorningAlertTime());
    }

    @Transactional
    public FirmProfile updateFirm(FirmUpdate u) {
        requireImage(u.logoFileId(), "Logo");
        requireImage(u.stampFileId(), "Stamp");
        requireImage(u.signatureFileId(), "Signature");
        row().updateFirm(u.name().trim(), trim(u.address()), trim(u.phone()), trim(u.registrationNo()),
                u.logoFileId(), u.stampFileId(), u.signatureFileId(), trim(u.proprietorName()), trim(u.proprietorNameMr()),
                trim(u.proprietorMobile()));
        return firm();
    }

    @Transactional
    public OfficeSettings updateOffice(OfficeUpdate u) {
        if (!u.officeStart().isBefore(u.officeEnd())) {
            throw ApiException.badRequest(OFFICE_HOURS_INVALID, "Office end time must be after the start time.");
        }
        Set<DayOfWeek> off = u.weeklyOff() == null ? Set.of() : u.weeklyOff();
        if (off.size() >= 7) {
            throw ApiException.badRequest(WEEKLY_OFF_INVALID, "At least one day of the week must be a working day.");
        }
        row().updateOffice(u.officeLat(), u.officeLng(), u.radiusM(), u.officeStart(), u.officeEnd(), u.graceMin(),
                off, u.alertLeadDays(), u.morningAlertTime());
        return office();
    }

    // ------------------------------------------------------------------------------------------ holidays

    @Transactional(readOnly = true)
    public List<Holiday> holidays(LocalDate from, LocalDate to) {
        return holidays.findActiveBetween(from, to);
    }

    @Transactional
    public Holiday addHoliday(LocalDate date, String name) {
        if (holidays.findActiveOn(date).isPresent()) {
            throw ApiException.conflict(HOLIDAY_EXISTS, "There is already a holiday on " + date + ".");
        }
        return holidays.save(new Holiday(date, name.trim()));
    }

    @Transactional
    public void deleteHoliday(UUID id) {
        holidays.findActive(id)
                .orElseThrow(() -> ApiException.notFound(HOLIDAY_NOT_FOUND, "Holiday not found."))
                .delete(clock.instant());
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isHoliday(LocalDate date) {
        return holidays.findActiveOn(date).isPresent();
    }

    @Override
    @Transactional(readOnly = true)
    public List<LocalDate> holidaysBetween(LocalDate from, LocalDate to) {
        return holidays.findActiveBetween(from, to).stream().map(Holiday::getDate).toList();
    }

    // ------------------------------------------------------------------------------------------ helpers

    private FirmSettings row() {
        return settings.findSingleton().orElseThrow(() -> new IllegalStateException("firm_settings row missing"));
    }

    private void requireImage(UUID fileId, String what) {
        if (fileId == null) {
            return;
        }
        FileInfo f = files.find(fileId).orElseThrow(() -> ApiException.badRequest(SETTINGS_FILE_INVALID,
                what + " file not found. Upload it first."));
        if (!f.mime().startsWith("image/")) {
            throw ApiException.badRequest(SETTINGS_FILE_INVALID, what + " must be a PNG or JPG image.");
        }
    }

    private static String trim(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
