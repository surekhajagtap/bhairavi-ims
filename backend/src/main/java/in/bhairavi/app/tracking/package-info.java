/**
 * Location tracking of staff phones (client request 16 Dec 2026, ADR-005): the phone sends a point every few
 * minutes while tracking is on (after login; in WORK_HOURS mode only in office hours on working days or while an
 * outside-office to-do is open), plus points at the start / done of outside to-dos. Each person agrees once (DPDP
 * Act). Routes are visible to Admin and Super Admin only; every view is logged (without coordinates). Points are
 * deleted after the retention days.
 */
@org.springframework.modulith.ApplicationModule(displayName = "Location tracking")
package in.bhairavi.app.tracking;
