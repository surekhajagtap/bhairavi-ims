package in.bhairavi.app.settings;

import java.time.LocalDate;
import java.util.List;

/** Public API of the settings module, used by attendance, TAT, reminders and PDFs. */
public interface SettingsFacade {

    FirmProfile firm();

    OfficeSettings office();

    TrackingSettings tracking();

    boolean isHoliday(LocalDate date);

    /** Holiday dates from {@code from} to {@code to}, both inclusive. */
    List<LocalDate> holidaysBetween(LocalDate from, LocalDate to);
}
