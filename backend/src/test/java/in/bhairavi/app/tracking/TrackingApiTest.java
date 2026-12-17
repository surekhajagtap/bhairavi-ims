package in.bhairavi.app.tracking;

import static in.bhairavi.app.support.AuthClient.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import in.bhairavi.app.shared.time.BusinessTime;
import in.bhairavi.app.support.AuthClient;
import in.bhairavi.app.support.IntegrationTest;
import in.bhairavi.app.support.TestOtpSender;
import in.bhairavi.app.tracking.application.TrackingService;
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

/** Location tracking (ADR-005): consent, the allowed time window, route for Admin / Super Admin only, clean-up, gaps. */
class TrackingApiTest extends IntegrationTest {

    private static final AtomicInteger SEQ = new AtomicInteger(1500);

    @Autowired
    MockMvc mvc;
    @Autowired
    JsonMapper json;
    @Autowired
    TestOtpSender otp;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    TrackingService tracking;

    AuthClient auth;
    String owner;

    @BeforeEach
    void setUp() throws Exception {
        auth = new AuthClient(mvc, json, otp);
        owner = auth.loginOwner();
        send(put("/api/v1/settings/office"), owner, Map.of("officeLat", 20.548, "officeLng", 74.228, "radiusM", 100,
                "officeStart", "08:00", "officeEnd", "19:00", "graceMin", 10, "weeklyOff", List.of("SUNDAY"),
                "alertLeadDays", 2, "morningAlertTime", "09:00")).andExpect(status().isOk());
        send(put("/api/v1/settings/tracking"), owner, Map.of("enabled", true, "mode", "WORK_HOURS", "intervalMin", 15,
                "retentionDays", 180)).andExpect(status().isOk());
    }

    @Test
    void consentFirstThenOnlyWorkingTimeIsKept() throws Exception {
        User asha = user("EMPLOYEE");
        JsonNode config = getJson("/api/v1/tracking/config", asha.token);
        assertThat(config.get("consentNeeded").asBoolean()).isTrue();
        assertThat(config.get("intervalMin").asInt()).isEqualTo(15);
        LocalDate day = lastWorkingDay();
        upload(asha.token, List.of(point(at(day, "10:00"), 20.548, 74.228))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TRACKING_CONSENT_REQUIRED"));

        send(post("/api/v1/tracking/consent"), asha.token, Map.of("version", TrackingService.CONSENT_VERSION))
                .andExpect(status().isNoContent());
        assertThat(getJson("/api/v1/tracking/config", asha.token).get("consentNeeded").asBoolean()).isFalse();

        // Not checked in yet: nothing is kept, even in office hours (owner, 16 Dec 2026: only when present).
        assertThat(json.readTree(upload(asha.token, List.of(point(at(day, "10:00"), 20.548, 74.228)))
                .andReturn().getResponse().getContentAsString()).get("saved").asInt()).isZero();

        present(asha, day, "09:30", "18:00");
        LocalDate sunday = day.with(java.time.temporal.TemporalAdjusters.previous(DayOfWeek.SUNDAY));
        JsonNode r = json.readTree(upload(asha.token, List.of(
                point(at(day, "09:10"), 20.548, 74.228),          // before check-in: not kept
                point(at(day, "10:00"), 20.548, 74.228),
                point(at(day, "10:00"), 20.548, 74.228),          // the same point again (queue resend)
                point(at(day, "11:15"), 20.560, 74.240),
                point(at(day, "18:30"), 20.548, 74.228),          // after check-out: not kept
                point(at(day, "22:30"), 20.548, 74.228),          // after office hours: not kept
                point(at(sunday, "11:00"), 20.548, 74.228)))       // weekly off: not kept
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(r.get("saved").asInt()).isEqualTo(2);
        assertThat(r.get("skipped").asInt()).isEqualTo(4);
    }

    @Test
    void routeForAdminOnlyWithGapsDistanceAndViewLogged() throws Exception {
        User asha = user("EMPLOYEE");
        consent(asha);
        LocalDate day = lastWorkingDay();
        present(asha, day, "08:30", null);
        upload(asha.token, List.of(point(at(day, "09:00"), 20.548, 74.228), point(at(day, "09:15"), 20.557, 74.228),
                point(at(day, "11:30"), 20.557, 74.228))).andExpect(status().isOk());

        User admin = user("ADMIN");
        JsonNode route = getJson("/api/v1/tracking/route?userId=" + asha.id + "&date=" + day, admin.token);
        assertThat(route.get("points")).hasSize(3);
        assertThat(route.get("distanceKm").asDouble()).isBetween(0.9, 1.1); // 0.009° ≈ 1 km
        assertThat(route.get("gaps")).hasSize(1);
        assertThat(route.get("gaps").get(0).get("minutes").asInt()).isEqualTo(135);
        String logged = jdbc.queryForObject("select after_json::text from audit_log where action = 'VIEW' "
                + "and entity_type = 'LOCATION_ROUTE' and entity_id = ?::uuid order by at desc limit 1", String.class, asha.id);
        assertThat(logged).contains("points").doesNotContain("20.5", "74.2"); // no coordinates in the log

        // Owner decision 16 Dec 2026: Managers and Employees never see routes, not even for their team.
        User manager = user("MANAGER");
        mvc.perform(get("/api/v1/tracking/route?userId=" + asha.id + "&date=" + day).with(bearer(manager.token)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/tracking/route?userId=" + asha.id + "&date=" + day).with(bearer(asha.token)))
                .andExpect(status().isForbidden());
    }

    @Test
    void outsideToDoProofShowsTheDistanceFromThePlace() throws Exception {
        User asha = user("EMPLOYEE");
        consent(asha);
        String task = json.readTree(send(post("/api/v1/tasks"), owner, Map.of("title", "Bank work in Nashik",
                "assigneeIds", List.of(asha.id), "tatHours", 6, "outsideOffice", true, "placeText", "Nashik, College Road",
                "placeLat", 20.0050, "placeLng", 73.7600)).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get(0).get("id").asString();
        // Not checked in, but the outside-office to-do was open that day – that counts as present.
        LocalDate day = lastWorkingDay();
        jdbc.update("update task set started_at = ? where id = ?::uuid", java.sql.Timestamp.from(at(day, "08:00")), task);
        Map<String, Object> reached = point(at(day, "11:00"), 20.0051, 73.7601);
        reached.put("source", "TASK_REACHED");
        reached.put("taskId", task);
        Map<String, Object> done = point(at(day, "12:30"), 20.0300, 73.7600);
        done.put("source", "TASK_DONE");
        done.put("taskId", task);
        upload(asha.token, List.of(reached, done)).andExpect(status().isOk())
                .andExpect(jsonPath("$.saved").value(2));

        JsonNode route = getJson("/api/v1/tracking/route?userId=" + asha.id + "&date=" + day, owner);
        JsonNode proofs = route.get("tasks");
        assertThat(proofs).hasSize(2);
        assertThat(proofs.get(0).get("place").asString()).isEqualTo("Nashik, College Road");
        assertThat(proofs.get(0).get("metresFromPlace").asInt()).isLessThan(30);
        assertThat(proofs.get(0).get("far").asBoolean()).isFalse();
        assertThat(proofs.get(1).get("metresFromPlace").asInt()).isBetween(2700, 2850); // 0.025° ≈ 2.8 km
        assertThat(proofs.get(1).get("far").asBoolean()).isTrue();
    }

    @Test
    void oldPointsAreDeletedAndGapsAlertTheAdminOnce() throws Exception {
        User asha = user("EMPLOYEE");
        jdbc.update("insert into location_point (id, user_id, recorded_at, lat, lng, source) values "
                + "(gen_random_uuid(), ?, now() - interval '200 days', 20.5, 74.2, 'BACKGROUND')", asha.id);
        tracking.purge();
        assertThat(jdbc.queryForObject("select count(*) from location_point where user_id = ?", Long.class, asha.id)).isZero();

        LocalDate day = lastWorkingDay();
        Instant noon = at(day, "12:00");
        jdbc.update("insert into location_point (id, user_id, recorded_at, lat, lng, source) values "
                + "(gen_random_uuid(), ?, ?, 20.5, 74.2, 'BACKGROUND')", asha.id, java.sql.Timestamp.from(at(day, "10:50")));
        String sql = "select count(*) from notification where event = 'TRACKING_GAP' and entity_id = ? "
                + "and user_id = (select id from app_user where role = 'SUPER_ADMIN' limit 1)";
        tracking.gapAlerts(noon);
        assertThat(jdbc.queryForObject(sql, Long.class, asha.id)).isZero(); // not checked in: no alert
        present(asha, day, "09:00", null);
        tracking.gapAlerts(noon);
        tracking.gapAlerts(noon);
        assertThat(jdbc.queryForObject(sql, Long.class, asha.id)).isEqualTo(1); // once
    }

    @Test
    void settingsAndRights() throws Exception {
        User manager = user("MANAGER");
        send(put("/api/v1/settings/tracking"), manager.token, Map.of("enabled", true, "mode", "ALWAYS", "intervalMin", 15,
                "retentionDays", 180)).andExpect(status().isForbidden());
        // Owner, 16 Dec 2026: working time only – "always" is not offered.
        send(put("/api/v1/settings/tracking"), owner, Map.of("enabled", true, "mode", "ALWAYS", "intervalMin", 15,
                "retentionDays", 180)).andExpect(status().isBadRequest());
        send(put("/api/v1/settings/tracking"), owner, Map.of("enabled", true, "mode", "NIGHT", "intervalMin", 15,
                "retentionDays", 180)).andExpect(status().isBadRequest());
        JsonNode t = getJson("/api/v1/settings/tracking", owner);
        assertThat(t.get("retentionDays").asInt()).isEqualTo(180);
        assertThat(t.get("intervalMin").asInt()).isEqualTo(15);
        send(put("/api/v1/users/{id}/permissions", manager.id), owner, Map.of("permissions", List.of())).andExpect(status().isOk());
        String none = auth.login(manager.mobile, manager.password, manager.email);
        upload(none, List.of(point(Instant.now(), 20.5, 74.2))).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/tracking/config").with(bearer(none))).andExpect(status().isForbidden());
    }

    // ------------------------------------------------------------------------------------------ helpers

    /** Checked in (and maybe out) that day. */
    private void present(User u, LocalDate day, String in, String out) {
        jdbc.update("delete from attendance where user_id = ? and work_date = ?", u.id, day);
        jdbc.update("insert into attendance (id, user_id, work_date, status, in_at, out_at) values (gen_random_uuid(), ?, ?, "
                + "'PRESENT', ?, ?)", u.id, day, java.sql.Timestamp.from(at(day, in)),
                out == null ? null : java.sql.Timestamp.from(at(day, out)));
    }

    private void consent(User u) throws Exception {
        send(post("/api/v1/tracking/consent"), u.token, Map.of()).andExpect(status().isNoContent());
    }

    /** A working day (not Sunday, not a holiday) in the last 6 days, so points are not "too old". */
    private static LocalDate lastWorkingDay() {
        LocalDate d = LocalDate.now(BusinessTime.IST).minusDays(1);
        while (d.getDayOfWeek() == DayOfWeek.SUNDAY) {
            d = d.minusDays(1);
        }
        return d;
    }

    private static Instant at(LocalDate day, String time) {
        return day.atTime(java.time.LocalTime.parse(time)).atZone(BusinessTime.IST).toInstant();
    }

    private static Map<String, Object> point(Instant at, double lat, double lng) {
        Map<String, Object> p = new HashMap<>();
        p.put("recordedAt", at.toString());
        p.put("lat", lat);
        p.put("lng", lng);
        p.put("accuracyM", 12.0);
        p.put("source", "BACKGROUND");
        return p;
    }

    private ResultActions upload(String token, List<Map<String, Object>> points) throws Exception {
        return send(post("/api/v1/tracking/points"), token, Map.of("points", points));
    }

    record User(UUID id, String token, String mobile, String password, String email) {
    }

    private User user(String role) throws Exception {
        int n = SEQ.incrementAndGet();
        String mobile = "71" + String.format("%08d", n);
        String email = "trk" + n + "@test.local";
        String password = "password-" + n;
        UUID id = UUID.fromString(json.readTree(send(post("/api/v1/users"), owner, Map.of("name", "Track " + role + " " + n,
                "mobile", mobile, "email", email, "role", role, "password", password)).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("id").asString());
        return new User(id, auth.login(mobile, password, email), mobile, password, email);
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
