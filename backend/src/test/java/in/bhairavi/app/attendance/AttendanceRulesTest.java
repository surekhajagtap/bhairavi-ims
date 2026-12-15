package in.bhairavi.app.attendance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.time.Instant;
import java.time.LocalTime;

import in.bhairavi.app.attendance.domain.AttendanceRules;
import in.bhairavi.app.attendance.domain.GeoFence;
import org.junit.jupiter.api.Test;

/** ATT-02, ATT-03 and TRD 6.4, written before the code (CLAUDE.md: test-first). */
class AttendanceRulesTest {

    // Lohoner area, Nashik (approximate test point only).
    private static final double LAT = 20.5480;
    private static final double LNG = 74.2280;

    @Test
    void haversineDistanceInMetres() {
        assertThat(GeoFence.distanceM(LAT, LNG, LAT, LNG)).isZero();
        // 0.001° of latitude ≈ 111.2 m everywhere.
        assertThat(GeoFence.distanceM(LAT, LNG, LAT + 0.001, LNG)).isCloseTo(111.2, within(0.5));
        // Pune → Mumbai ≈ 120 km in a straight line.
        assertThat(GeoFence.distanceM(18.5204, 73.8567, 19.0760, 72.8777) / 1000).isCloseTo(120, within(3.0));
    }

    /** PRD 6 acceptance: login 200 m outside a 100 m radius → rejected. */
    @Test
    void twoHundredMetresOutsideAHundredMetreRadiusIsRejected() {
        GeoFence office = new GeoFence(LAT, LNG, 100);
        double[] point = metresNorth(300); // 300 m from the office = 200 m outside the circle
        GeoFence.Check c = office.check(point[0], point[1], 10.0);
        assertThat(c.inside()).isFalse();
        assertThat(c.distanceM()).isCloseTo(300, within(2.0));
        assertThat(c.outsideByM()).isCloseTo(200, within(2.0));
    }

    @Test
    void insideTheRadiusOrWithinThePhonesAccuracy() {
        GeoFence office = new GeoFence(LAT, LNG, 100);
        double[] at90 = metresNorth(90);
        assertThat(office.check(at90[0], at90[1], 5.0).inside()).isTrue();
        // 130 m away with ±40 m accuracy: may be inside (100 + 40).
        double[] at130 = metresNorth(130);
        assertThat(office.check(at130[0], at130[1], 40.0).inside()).isTrue();
        // Accuracy helps by at most 50 m (TRD 6.4): 160 m with ±80 m accuracy is outside.
        double[] at160 = metresNorth(160);
        assertThat(office.check(at160[0], at160[1], 80.0).inside()).isFalse();
        // No accuracy given counts as exact.
        assertThat(office.check(at130[0], at130[1], null).inside()).isFalse();
    }

    /** PRD 6 acceptance: login at 7:12 with 7:00 start and 10-min grace → Late, reason required. */
    @Test
    void sevenTwelveWithSevenStartAndTenMinutesGraceIsLate() {
        AttendanceRules rules = new AttendanceRules(LocalTime.of(7, 0), 10);
        assertThat(rules.isLate(ist("2027-01-04T07:12:00"))).isTrue();
        assertThat(rules.isLate(ist("2027-01-04T07:10:00"))).isFalse(); // exactly at the end of grace: on time
        assertThat(rules.isLate(ist("2027-01-04T07:10:59"))).isFalse();
        assertThat(rules.isLate(ist("2027-01-04T07:11:00"))).isTrue();
        assertThat(rules.isLate(ist("2027-01-04T06:45:00"))).isFalse();
        assertThat(rules.minutesLate(ist("2027-01-04T07:12:00"))).isEqualTo(2);
    }

    @Test
    void lateUsesIndiaTimeNotUtc() {
        AttendanceRules rules = new AttendanceRules(LocalTime.of(8, 0), 10);
        // 02:45 UTC = 8:15 IST → late.
        assertThat(rules.isLate(Instant.parse("2027-01-04T02:45:00Z"))).isTrue();
        // 02:35 UTC = 8:05 IST → on time.
        assertThat(rules.isLate(Instant.parse("2027-01-04T02:35:00Z"))).isFalse();
    }

    @Test
    void hoursWorked() {
        assertThat(AttendanceRules.workedMinutes(ist("2027-01-04T08:05:00"), ist("2027-01-04T18:50:00"))).isEqualTo(645);
        assertThat(AttendanceRules.workedMinutes(ist("2027-01-04T08:05:00"), ist("2027-01-04T08:04:00"))).isZero();
    }

    @Test
    void poorAccuracyOrMockedLocationIsFlagged() {
        assertThat(AttendanceRules.flag(false, 30.0)).isNull();
        assertThat(AttendanceRules.flag(true, 10.0)).isEqualTo("Location may be fake (mock location app)");
        assertThat(AttendanceRules.flag(false, 150.0)).isEqualTo("Weak GPS (±150 m)");
        assertThat(AttendanceRules.flag(false, null)).isNull();
    }

    private static Instant ist(String local) {
        return java.time.LocalDateTime.parse(local).atZone(java.time.ZoneId.of("Asia/Kolkata")).toInstant();
    }

    private static double[] metresNorth(double m) {
        return new double[] {LAT + m / 111_195.0, LNG};
    }
}
