package in.bhairavi.app.task.application;

import java.time.LocalTime;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Office hours for TAT until the Super Admin sets them in Settings (then Settings win), and how long after the due
 * time a late to-do goes to the Super Admin (TRD 6.5: 2 working hours).
 */
@ConfigurationProperties("bhairavi.tasks")
public record TaskProperties(LocalTime defaultOfficeStart, LocalTime defaultOfficeEnd, Integer escalateAfterMin) {

    public TaskProperties {
        defaultOfficeStart = defaultOfficeStart == null ? LocalTime.of(8, 0) : defaultOfficeStart;
        defaultOfficeEnd = defaultOfficeEnd == null ? LocalTime.of(19, 0) : defaultOfficeEnd;
        escalateAfterMin = escalateAfterMin == null ? 120 : escalateAfterMin;
    }
}
