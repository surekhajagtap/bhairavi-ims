/**
 * Attendance (PRD 4.3, ATT-01..05, 07; TRD 6.4): check-in and check-out from the Android app with GPS inside the
 * office circle, Late after start + grace with a reason, outside the office only with an outside-office to-do for
 * today, hours worked, Admin review flags. The server's clock is used, never the phone's.
 */
@org.springframework.modulith.ApplicationModule(displayName = "Attendance")
package in.bhairavi.app.attendance;
