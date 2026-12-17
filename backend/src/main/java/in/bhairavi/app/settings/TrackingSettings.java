package in.bhairavi.app.settings;

/**
 * Location tracking of staff phones (ADR-005). {@code mode} is always WORK_HOURS (owner, 16 Dec 2026): only within
 * office hours on working days, and only while the person is checked in or doing an outside-office to-do.
 */
public record TrackingSettings(boolean enabled, String mode, int intervalMin, int retentionDays) {
}
