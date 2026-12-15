package in.bhairavi.app.settings.api;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Set;
import java.util.UUID;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import in.bhairavi.app.settings.domain.Holiday;

final class SettingsDtos {

    private SettingsDtos() {
    }

    record FirmRequest(
            @NotBlank @Size(max = 200) String name,
            @Size(max = 1000) String address,
            @Size(max = 40) String phone,
            @Size(max = 60) String registrationNo,
            UUID logoFileId,
            UUID stampFileId,
            UUID signatureFileId,
            @Size(max = 120) String proprietorName,
            @Size(max = 120) String proprietorNameMr,
            @Size(max = 15) String proprietorMobile) {
    }

    /** Times are IST wall-clock times, e.g. "10:00". Weekly off as day names, e.g. ["SUNDAY"]. */
    record OfficeRequest(
            @NotNull @DecimalMin("-90") @DecimalMax("90") BigDecimal officeLat,
            @NotNull @DecimalMin("-180") @DecimalMax("180") BigDecimal officeLng,
            @NotNull @Min(10) @Max(5000) Integer radiusM,
            @NotNull LocalTime officeStart,
            @NotNull LocalTime officeEnd,
            @NotNull @Min(0) @Max(240) Integer graceMin,
            @NotNull Set<DayOfWeek> weeklyOff,
            @NotNull @Min(0) @Max(30) Integer alertLeadDays,
            @NotNull LocalTime morningAlertTime) {
    }

    record HolidayRequest(@NotNull LocalDate date, @NotBlank @Size(max = 120) String name) {
    }

    record HolidayResponse(UUID id, LocalDate date, String name) {
        static HolidayResponse of(Holiday h) {
            return new HolidayResponse(h.getId(), h.getDate(), h.getName());
        }
    }
}
