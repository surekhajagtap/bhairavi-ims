package in.bhairavi.app.attendance;

import static in.bhairavi.app.support.AuthClient.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import in.bhairavi.app.attendance.application.AttendanceService;
import in.bhairavi.app.attendance.application.AttendanceService.Reading;
import in.bhairavi.app.attendance.domain.Attendance;
import in.bhairavi.app.attendance.domain.AttendanceStatus;
import in.bhairavi.app.shared.error.ApiException;
import in.bhairavi.app.shared.security.AuthUser;
import in.bhairavi.app.shared.security.DataScope;
import in.bhairavi.app.shared.time.BusinessTime;
import in.bhairavi.app.support.AuthClient;
import in.bhairavi.app.support.IntegrationTest;
import in.bhairavi.app.support.TestOtpSender;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Attendance: ATT-01..05, 07 and the PRD 6 examples, with fixed server times where time matters. */
class AttendanceApiTest extends IntegrationTest {

    private static final AtomicInteger SEQ = new AtomicInteger(1100);
    private static final BigDecimal LAT = new BigDecimal("20.548000");
    private static final BigDecimal LNG = new BigDecimal("74.228000");

    @Autowired
    MockMvc mvc;
    @Autowired
    JsonMapper json;
    @Autowired
    TestOtpSender otp;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    AttendanceService attendance;
    @Autowired
    in.bhairavi.app.attendance.application.AttendanceReports reports;

    AuthClient auth;
    String owner;

    @BeforeEach
    void setUp() throws Exception {
        auth = new AuthClient(mvc, json, otp);
        owner = auth.loginOwner();
        office("08:00", 10);
    }

    @Test
    void insideTheOfficeOnTimeThenCheckOutWithHoursWorked() {
        AuthUser asha = staff();
        Attendance in = attendance.checkIn(asha, at(5), ist("2027-01-04T08:05"));
        assertThat(in.getStatus()).isEqualTo(AttendanceStatus.PRESENT);
        assertThat(in.getInDistanceM()).isBetween(4, 7);
        assertThat(in.getMinutesLate()).isZero();
        assertThatThrownBy(() -> attendance.checkIn(asha, at(5), ist("2027-01-04T09:00")))
                .isInstanceOf(ApiException.class).hasFieldOrPropertyWithValue("code", "ALREADY_CHECKED_IN");

        Attendance out = attendance.checkOut(asha, at(20), ist("2027-01-04T18:50"));
        assertThat(out.getWorkedMin()).isEqualTo(645); // 10 h 45 min
        assertThat(out.getOutDistanceM()).isBetween(18, 23);
        assertThatThrownBy(() -> attendance.checkOut(asha, at(20), ist("2027-01-04T19:00")))
                .isInstanceOf(ApiException.class).hasFieldOrPropertyWithValue("code", "ALREADY_CHECKED_OUT");
        assertThatThrownBy(() -> attendance.checkOut(asha, at(20), ist("2027-01-05T19:00")))
                .isInstanceOf(ApiException.class).hasFieldOrPropertyWithValue("code", "NOT_CHECKED_IN");
        assertThat(jdbc.queryForObject("select count(*) from audit_log where entity_type = 'ATTENDANCE' "
                + "and entity_id = ?", Long.class, in.getId())).isEqualTo(2);
    }

    /** PRD 6: login 200 m outside a 100 m radius → rejected. */
    @Test
    void twoHundredMetresOutsideTheRadiusIsRejected() {
        AuthUser asha = staff();
        assertThatThrownBy(() -> attendance.checkIn(asha, at(300), ist("2027-01-04T08:05")))
                .isInstanceOf(ApiException.class)
                .hasFieldOrPropertyWithValue("code", "OUTSIDE_OFFICE")
                .hasMessageContaining("You are 300 m from the office").hasMessageContaining("within 100 m");
    }

    /** PRD 6: login at 7:12 with 7:00 start and 10-min grace → Late with reason required. */
    @Test
    void lateNeedsAReason() throws Exception {
        office("07:00", 10);
        try {
            AuthUser asha = staff();
            assertThatThrownBy(() -> attendance.checkIn(asha, at(5), ist("2027-01-05T07:12")))
                    .isInstanceOf(ApiException.class).hasFieldOrPropertyWithValue("code", "LATE_REASON_REQUIRED")
                    .hasMessageContaining("2 minutes late");
            Attendance late = attendance.checkIn(asha, new Reading(LAT, LNG, 5.0, false, "Bus was late"),
                    ist("2027-01-05T07:12"));
            assertThat(late.getStatus()).isEqualTo(AttendanceStatus.LATE);
            assertThat(late.getMinutesLate()).isEqualTo(2);
            assertThat(late.getLateReason()).isEqualTo("Bus was late");
            // On a weekly off or holiday nobody is late.
            AuthUser ravi = staff();
            Attendance holiday = attendance.checkIn(ravi, at(5), ist("2027-01-26T11:00")); // Republic Day (seeded)
            assertThat(holiday.getStatus()).isEqualTo(AttendanceStatus.PRESENT);
        } finally {
            office("08:00", 10);
        }
    }

    @Test
    void outsideTheOfficeOnlyWithAnOutsideOfficeToDo() throws Exception {
        TestUser asha = user("EMPLOYEE");
        AuthUser a = authUser(asha.id);
        assertThatThrownBy(() -> attendance.checkIn(a, at(5_000), Instant.now()))
                .hasFieldOrPropertyWithValue("code", "OUTSIDE_OFFICE").hasMessageContaining("5.0 km");
        String task = json.readTree(send(post("/api/v1/tasks"), owner, Map.of("title", "Visit investor at Deola",
                "assigneeIds", List.of(asha.id), "tatHours", 4, "outsideOffice", true)).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get(0).get("id").asString();
        Attendance out = attendance.checkIn(a, at(5_000), Instant.now());
        assertThat(out.getStatus()).isEqualTo(AttendanceStatus.OUT_ON_DUTY);
        assertThat(out.getTaskId()).hasToString(task);
        assertThat(out.getInDistanceM()).isBetween(4_990, 5_010);
    }

    @Test
    void mockedOrWeakGpsIsSavedButFlagged() {
        AuthUser asha = staff();
        Attendance a = attendance.checkIn(asha, new Reading(LAT, LNG, 150.0, true, null), ist("2027-01-06T08:00"));
        assertThat(a.isFlagged()).isTrue();
        assertThat(a.getFlagReason()).contains("mock location").doesNotContain("Weak GPS"); // one reason is enough
    }

    @Test
    void officeLocationMustBeSetFirst() throws Exception {
        jdbc.update("update firm_settings set office_lat = null");
        try {
            TestUser asha = user("EMPLOYEE");
            send(post("/api/v1/attendance/check-in"), asha.token, Map.of("lat", LAT, "lng", LNG, "accuracyM", 5))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("OFFICE_NOT_SET"));
            mvc.perform(get("/api/v1/attendance/today").with(bearer(asha.token))).andExpect(status().isOk())
                    .andExpect(jsonPath("$.officeSet").value(false)).andExpect(jsonPath("$.required").value(true));
        } finally {
            office("08:00", 10);
        }
    }

    @Test
    void appEndpointsScopeAnd403() throws Exception {
        TestUser manager = user("MANAGER");
        TestUser asha = user("EMPLOYEE", manager.id);
        TestUser other = user("EMPLOYEE", null);
        // Over HTTP with the real clock; a reason is sent in case the test runs after the grace time.
        send(post("/api/v1/attendance/check-in"), asha.token, Map.of("lat", LAT, "lng", LNG, "accuracyM", 8,
                "lateReason", "Test")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.userName").value(org.hamcrest.Matchers.startsWith("Att EMPLOYEE")));
        send(post("/api/v1/attendance/check-in"), other.token, Map.of("lat", LAT, "lng", LNG, "lateReason", "Test"))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/v1/attendance/today").with(bearer(asha.token)))
                .andExpect(jsonPath("$.officeSet").value(true)).andExpect(jsonPath("$.record.status").exists());
        String month = BusinessTime.today(java.time.Clock.systemUTC()).toString().substring(0, 7);
        assertThat(getJson("/api/v1/attendance/me?month=" + month, asha.token)).hasSize(1);

        // Scope: an employee sees only themselves, a manager their team, the owner everyone.
        assertThat(getJson("/api/v1/attendance", asha.token).findValuesAsString("userId")).containsOnly(asha.id.toString());
        assertThat(getJson("/api/v1/attendance", manager.token).findValuesAsString("userId"))
                .contains(asha.id.toString()).doesNotContain(other.id.toString());
        assertThat(getJson("/api/v1/attendance", owner).findValuesAsString("userId"))
                .contains(asha.id.toString(), other.id.toString());
        mvc.perform(get("/api/v1/attendance?month=" + month + "&userId=" + other.id).with(bearer(manager.token)))
                .andExpect(status().isNotFound());

        // Without the rights: 403.
        send(put("/api/v1/users/{id}/permissions", other.id), owner, Map.of("permissions", List.of())).andExpect(status().isOk());
        String noRights = auth.login(other.mobile, other.password, other.email);
        send(post("/api/v1/attendance/check-in"), noRights, Map.of("lat", LAT, "lng", LNG)).andExpect(status().isForbidden());
        send(post("/api/v1/attendance/check-out"), noRights, Map.of("lat", LAT, "lng", LNG)).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/attendance").with(bearer(noRights))).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/attendance/today").with(bearer(noRights))).andExpect(status().isForbidden());
        // Bad input.
        send(post("/api/v1/attendance/check-in"), asha.token, Map.of("lat", 95, "lng", LNG)).andExpect(status().isBadRequest());
    }

    // ------------------------------------------------------------------------------------------ Step 3: board, report

    @Test
    void dayBoardShowsWhoIsInLateNotInAbsentOrOff() throws Exception {
        TestUser manager = user("MANAGER");
        TestUser asha = user("EMPLOYEE", manager.id);
        TestUser ravi = user("EMPLOYEE", manager.id);
        TestUser other = user("EMPLOYEE", null);
        attendance.checkIn(authUser(asha.id), new Reading(LAT, LNG, 5.0, false, "Traffic"), ist("2027-01-11T08:25"));

        JsonNode board = getJson("/api/v1/attendance/board?date=2027-01-11", manager.token);
        assertThat(board.get("dayType").asString()).isEqualTo("WORKING");
        assertThat(state(board, asha.id)).isEqualTo("LATE");
        assertThat(board.findValuesAsString("userId")).contains(manager.id.toString(), ravi.id.toString())
                .doesNotContain(other.id.toString()); // team only
        assertThat(state(board, ravi.id)).isEqualTo("NOT_IN"); // the day has not passed yet

        // The night after: absent (once), shown as ABSENT.
        assertThat(reports.markAbsent(java.time.LocalDate.of(2027, 1, 11))).isPositive();
        assertThat(reports.markAbsent(java.time.LocalDate.of(2027, 1, 11))).isZero();
        assertThat(state(getJson("/api/v1/attendance/board?date=2027-01-11", owner), ravi.id)).isEqualTo("ABSENT");
        // Sunday and holidays: nobody is absent.
        assertThat(reports.markAbsent(java.time.LocalDate.of(2027, 1, 10))).isZero();
        JsonNode sunday = getJson("/api/v1/attendance/board?date=2027-01-10", owner);
        assertThat(sunday.get("dayType").asString()).isEqualTo("WEEKLY_OFF");
        assertThat(state(sunday, ravi.id)).isEqualTo("OFF");
        assertThat(getJson("/api/v1/attendance/board?date=2027-01-26", owner).get("dayType").asString()).isEqualTo("HOLIDAY");
        // The Super Admin does not need to check in, so is not on the board.
        assertThat(getJson("/api/v1/attendance/board?date=2027-01-11", owner).findValuesAsString("role")).doesNotContain("SUPER_ADMIN");
    }

    @Test
    void monthlyReportAndExcel() throws Exception {
        TestUser asha = user("EMPLOYEE");
        TestUser ravi = user("EMPLOYEE");
        AuthUser a = authUser(asha.id);
        attendance.checkIn(a, new Reading(LAT, LNG, 5.0, false, "Bus"), ist("2026-12-14T08:22"));
        attendance.checkOut(a, at(5), ist("2026-12-14T18:52"));
        attendance.checkIn(a, at(5), ist("2026-12-01T07:55"));

        java.time.LocalDate today = java.time.LocalDate.now(BusinessTime.IST);
        long workingBefore = java.util.stream.Stream.iterate(java.time.LocalDate.of(2026, 12, 1), d -> d.plusDays(1))
                .limit(31).filter(d -> d.isBefore(today) && d.getDayOfWeek() != java.time.DayOfWeek.SUNDAY).count();

        JsonNode report = getJson("/api/v1/attendance/report?month=2026-12", owner);
        JsonNode ashaRow = row(report, asha.id);
        assertThat(ashaRow.get("present").asInt()).isEqualTo(2);
        assertThat(ashaRow.get("late").asInt()).isEqualTo(1);
        assertThat(ashaRow.get("workedMin").asLong()).isEqualTo(630); // 8:22 → 18:52
        assertThat(ashaRow.get("absent").asLong()).isEqualTo(workingBefore - 2);
        assertThat(row(report, ravi.id).get("absent").asLong()).isEqualTo(workingBefore);
        // An employee sees only their own line.
        assertThat(getJson("/api/v1/attendance/report?month=2026-12", asha.token).findValuesAsString("userId"))
                .containsOnly(asha.id.toString());

        byte[] xlsx = mvc.perform(get("/api/v1/attendance/report.xlsx?month=2026-12").with(bearer(owner)))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string("Content-Disposition", "attachment; filename=\"attendance-2026-12.xlsx\""))
                .andReturn().getResponse().getContentAsByteArray();
        try (var wb = new org.apache.poi.xssf.usermodel.XSSFWorkbook(new java.io.ByteArrayInputStream(xlsx))) {
            var summary = wb.getSheetAt(0);
            assertThat(summary.getRow(0).getCell(0).getStringCellValue()).isEqualTo("Name");
            boolean found = false;
            for (var r : summary) {
                if (r.getRowNum() > 0 && r.getCell(0).getStringCellValue().equals(ashaRow.get("name").asString())) {
                    found = true;
                    assertThat(r.getCell(7).getStringCellValue()).isEqualTo("10:30");
                }
            }
            assertThat(found).isTrue();
            assertThat(wb.getSheet("Days").getPhysicalNumberOfRows()).isGreaterThan(1);
        }
        assertThat(jdbc.queryForObject("select count(*) from audit_log where action = 'EXPORT' and entity_type = 'ATTENDANCE' "
                + "and after_json->>'month' = '2026-12'", Long.class)).isPositive();

        // Without the right: 403.
        send(put("/api/v1/users/{id}/permissions", ravi.id), owner, Map.of("permissions", List.of())).andExpect(status().isOk());
        String noRights = auth.login(ravi.mobile, ravi.password, ravi.email);
        mvc.perform(get("/api/v1/attendance/board").with(bearer(noRights))).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/attendance/report?month=2026-12").with(bearer(noRights))).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/attendance/report.xlsx?month=2026-12").with(bearer(noRights))).andExpect(status().isForbidden());
    }

    private static String state(JsonNode board, UUID user) {
        for (JsonNode r : board.get("rows")) {
            if (r.get("userId").asString().equals(user.toString())) {
                return r.get("state").asString();
            }
        }
        throw new AssertionError("not on the board: " + user);
    }

    private static JsonNode row(JsonNode report, UUID user) {
        for (JsonNode r : report) {
            if (r.get("userId").asString().equals(user.toString())) {
                return r;
            }
        }
        throw new AssertionError("not in the report: " + user);
    }

    // ------------------------------------------------------------------------------------------ helpers

    private void office(String start, int grace) throws Exception {
        send(put("/api/v1/settings/office"), owner, Map.of("officeLat", LAT, "officeLng", LNG, "radiusM", 100,
                "officeStart", start, "officeEnd", "19:00", "graceMin", grace, "weeklyOff", List.of("SUNDAY"),
                "alertLeadDays", 2, "morningAlertTime", "09:00")).andExpect(status().isOk());
    }

    /** A point {@code metres} north of the office. */
    private static Reading at(double metres) {
        return new Reading(LAT.add(BigDecimal.valueOf(metres / 111_195.0)).setScale(6, java.math.RoundingMode.HALF_UP),
                LNG, 5.0, false, null);
    }

    private static Instant ist(String local) {
        return LocalDateTime.parse(local).atZone(BusinessTime.IST).toInstant();
    }

    private AuthUser staff() {
        try {
            return authUser(user("EMPLOYEE").id);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static AuthUser authUser(UUID id) {
        return new AuthUser(id, "Test", "EMPLOYEE", Set.of("ATTENDANCE:MARK", "ATTENDANCE:VIEW"),
                Map.of("ATTENDANCE:VIEW", DataScope.OWN));
    }

    record TestUser(UUID id, String token, String mobile, String password, String email) {
    }

    private TestUser user(String role) throws Exception {
        return user(role, null);
    }

    private TestUser user(String role, UUID reportsTo) throws Exception {
        int n = SEQ.incrementAndGet();
        String mobile = "79" + String.format("%08d", n);
        String email = "att" + n + "@test.local";
        String password = "password-" + n;
        Map<String, Object> body = new HashMap<>(Map.of("name", "Att " + role + " " + n, "mobile", mobile, "email", email,
                "role", role, "password", password));
        if (reportsTo != null) {
            body.put("reportsTo", reportsTo);
        }
        UUID id = UUID.fromString(json.readTree(send(post("/api/v1/users"), owner, body).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("id").asString());
        return new TestUser(id, auth.login(mobile, password, email), mobile, password, email);
    }

    private ResultActions send(MockHttpServletRequestBuilder req, String token, Object body) throws Exception {
        return mvc.perform(req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body))
                .with(bearer(token)));
    }

    private JsonNode getJson(String path, String token) throws Exception {
        return json.readTree(mvc.perform(get(path).with(bearer(token)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }
}
