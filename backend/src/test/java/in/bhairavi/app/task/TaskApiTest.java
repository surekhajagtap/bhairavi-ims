package in.bhairavi.app.task;

import static in.bhairavi.app.support.AuthClient.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import in.bhairavi.app.support.AuthClient;
import in.bhairavi.app.support.IntegrationTest;
import in.bhairavi.app.support.TestOtpSender;
import in.bhairavi.app.task.application.TaskService;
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

/** To-dos: TASK-01 (give), 02 (who may give), 03 (status, accept / reopen), 05 (TAT), 06 (colours), 09 (roll over). */
class TaskApiTest extends IntegrationTest {

    private static final AtomicInteger SEQ = new AtomicInteger(700);

    @Autowired
    MockMvc mvc;
    @Autowired
    JsonMapper json;
    @Autowired
    TestOtpSender otp;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    TaskService taskService;

    AuthClient auth;
    String owner;
    UUID ownerId;

    @BeforeEach
    void setUp() throws Exception {
        auth = new AuthClient(mvc, json, otp);
        owner = auth.loginOwner();
        ownerId = UUID.fromString(getJson("/api/v1/me", owner).get("id").asString());
    }

    @Test
    void ownerGivesAToDoWithTheTypesUsualTimeAndChecklist() throws Exception {
        TestUser asha = user("EMPLOYEE", null);
        JsonNode types = getJson("/api/v1/task-types", owner);
        assertThat(types.findValuesAsString("name")).contains("Payout", "KYC follow-up", "Visit", "Bank work", "Other");
        String bankWork = id(types, "Bank work");

        JsonNode made = created(owner, Map.of("title", "Deposit cheques at SBI", "typeId", bankWork,
                "assigneeIds", List.of(asha.id), "priority", "HIGH", "checklist", List.of("Fill slip", "Get stamp")));
        JsonNode t = made.get(0);
        assertThat(t.get("tatMin").asInt()).isEqualTo(240); // Bank work: 4 h
        assertThat(t.get("status").asString()).isEqualTo("TODO");
        assertThat(t.get("slaState").asString()).isEqualTo("GREEN");
        assertThat(t.get("assignee").get("name").asString()).startsWith("Task EMPLOYEE");
        assertThat(Instant.parse(t.get("dueAt").asString())).isAfter(Instant.now());

        // Asha sees it on her board (today or later, depending on the time the test runs) and got an alert.
        List<String> mine = new ArrayList<>();
        mine.addAll(getJson("/api/v1/tasks?view=TODAY", asha.token).get("content").findValuesAsString("id"));
        mine.addAll(getJson("/api/v1/tasks?view=LATER", asha.token).get("content").findValuesAsString("id"));
        assertThat(mine).contains(t.get("id").asString());
        assertThat(getJson("/api/v1/notifications", asha.token).get("items").findValuesAsString("title"))
                .contains("New to-do: Deposit cheques at SBI");
        JsonNode detail = getJson("/api/v1/tasks/" + t.get("id").asString(), asha.token);
        assertThat(detail.get("checklist").findValuesAsString("text")).containsExactly("Fill slip", "Get stamp");
        assertThat(detail.get("canWork").asBoolean()).isTrue();
        assertThat(detail.get("canCheck").asBoolean()).isFalse();
    }

    @Test
    void severalPeopleGetTheirOwnCopy() throws Exception {
        TestUser a = user("EMPLOYEE", null);
        TestUser b = user("EMPLOYEE", null);
        JsonNode made = created(owner, Map.of("title", "Visit the bank", "assigneeIds", List.of(a.id, b.id), "tatHours", 2));
        assertThat(made).hasSize(2);
        assertThat(made.get(0).get("groupId").asString()).isEqualTo(made.get(1).get("groupId").asString());
        assertThat(made.get(0).get("tatMin").asInt()).isEqualTo(120);
    }

    @Test
    void doneThenAcceptOrReopen() throws Exception {
        TestUser asha = user("EMPLOYEE", null);
        String id = created(owner, Map.of("title", "Collect KYC papers", "assigneeIds", List.of(asha.id), "tatHours", 4))
                .get(0).get("id").asString();

        // Only the person doing it changes the status; the giver checks it.
        action(id, "accept", owner, null).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("TASK_STATUS_INVALID"));
        action(id, "start", asha.token, null).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("IN_PROGRESS"));
        action(id, "done", asha.token, Map.of("remark", "Got Aadhaar and PAN copies"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("DONE"));
        assertThat(getJson("/api/v1/notifications", owner).get("items").findValuesAsString("title"))
                .contains("Finished: Collect KYC papers");
        assertThat(getJson("/api/v1/tasks?view=GIVEN", owner).get("content").findValuesAsString("id")).contains(id);

        action(id, "reopen", owner, Map.of("reason", " ")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("TASK_REASON_REQUIRED"));
        action(id, "reopen", owner, Map.of("reason", "PAN copy is not clear"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("TODO"))
                .andExpect(jsonPath("$.reopenCount").value(1));
        assertThat(getJson("/api/v1/notifications", asha.token).get("items").findValuesAsString("body"))
                .anySatisfy(b -> assertThat(b).contains("Reason: PAN copy is not clear"));

        action(id, "done", asha.token, null).andExpect(status().isOk());
        action(id, "accept", asha.token, null).andExpect(status().isForbidden()); // not hers to accept
        action(id, "accept", owner, null).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CLOSED"));
        assertThat(getJson("/api/v1/tasks?view=FINISHED", asha.token).get("content").findValuesAsString("id")).contains(id);
        assertThat(jdbc.queryForObject("select count(*) from audit_log where entity_type = 'TASK' and entity_id = ?::uuid",
                Long.class, id)).isGreaterThanOrEqualTo(5);
    }

    @Test
    void ownToDoClosesWhenDoneAndCantDoNeedsAReason() throws Exception {
        TestUser asha = user("EMPLOYEE", null);
        String own = created(asha.token, Map.of("title", "Call Ramesh", "tatHours", 1)).get(0).get("id").asString();
        action(own, "done", asha.token, null).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CLOSED"));

        String given = created(owner, Map.of("title", "Visit Nashik office", "assigneeIds", List.of(asha.id), "tatHours", 8))
                .get(0).get("id").asString();
        action(given, "cant-do", asha.token, Map.of("reason", "")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("TASK_REASON_REQUIRED"));
        action(given, "cant-do", asha.token, Map.of("reason", "Bus strike")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANT_DO"));
    }

    @Test
    void whoMayGiveToWhom() throws Exception {
        TestUser manager = user("MANAGER", null);
        TestUser inTeam = user("EMPLOYEE", manager.id);
        TestUser other = user("EMPLOYEE", null);

        // Employee: only themselves.
        assertThat(created(other.token, Map.of("title", "x", "tatHours", 1, "assigneeIds", List.of(inTeam.id)), 403)
                .get("code").asString()).isEqualTo("TASK_ASSIGNEE_NOT_ALLOWED");
        // Manager: own team, not others.
        assertThat(getJson("/api/v1/tasks/people", manager.token).findValuesAsString("id"))
                .contains(inTeam.id.toString(), manager.id.toString()).doesNotContain(other.id.toString());
        created(manager.token, Map.of("title", "Team work", "tatHours", 1, "assigneeIds", List.of(inTeam.id)));
        created(manager.token, Map.of("title", "Not my team", "tatHours", 1, "assigneeIds", List.of(other.id)), 403);

        // Other people's to-dos are not visible.
        String id = created(owner, Map.of("title", "Private", "tatHours", 1, "assigneeIds", List.of(inTeam.id)))
                .get(0).get("id").asString();
        mvc.perform(get("/api/v1/tasks/" + id).with(bearer(other.token))).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/tasks/" + id).with(bearer(manager.token))).andExpect(status().isOk()); // team
        action(id, "start", other.token, null).andExpect(status().isNotFound());

        // Without the right: 403.
        send(put("/api/v1/users/{id}/permissions", other.id), owner, Map.of("permissions", List.of())).andExpect(status().isOk());
        String noRights = auth.login(other.mobile, other.password, other.email);
        mvc.perform(get("/api/v1/tasks").with(bearer(noRights))).andExpect(status().isForbidden());
        send(post("/api/v1/tasks"), noRights, Map.of("title", "x", "tatHours", 1)).andExpect(status().isForbidden());
        send(post("/api/v1/task-types"), noRights, Map.of("name", "x", "usualHours", 1)).andExpect(status().isForbidden());
    }

    @Test
    void needsATimeAndAFutureFinish() throws Exception {
        assertThat(created(owner, Map.of("title", "No time"), 400).get("code").asString()).isEqualTo("TASK_TIME_REQUIRED");
        created(owner, Map.of("title", "Past", "dueAt", Instant.now().minusSeconds(60).toString()), 400);
        JsonNode t = created(owner, Map.of("title", "By a time", "dueAt", Instant.now().plus(3, ChronoUnit.DAYS).toString())).get(0);
        assertThat(t.get("tatMin").asInt()).isPositive();
    }

    /** TASK-06 colours and TASK-09 roll-over, with the times moved into the past. */
    @Test
    void amberThenRedThenSuperAdminAndLateWorkRollsOver() throws Exception {
        TestUser asha = user("EMPLOYEE", null);
        TestUser admin = user("ADMIN", null);
        String id = created(admin.token, Map.of("title", "Update bank sheet", "assigneeIds", List.of(asha.id), "tatHours", 4))
                .get(0).get("id").asString();
        Instant now = Instant.now();

        // 80 % of the time used: amber, alert to Asha.
        jdbc.update("update task set amber_at = ? where id = ?::uuid", java.sql.Timestamp.from(now.minusSeconds(60)), id);
        taskService.colours(now);
        assertThat(sla(id)).isEqualTo("AMBER");
        assertThat(titles(asha.id, "TASK_AMBER")).containsExactly("Time almost over: Update bank sheet");

        // Past the due time: red, alert to the Admin who gave it; on Asha's Today list and the Late list.
        jdbc.update("update task set due_at = ? where id = ?::uuid", java.sql.Timestamp.from(now.minusSeconds(30)), id);
        taskService.colours(now);
        assertThat(sla(id)).isEqualTo("RED");
        assertThat(titles(admin.id, "TASK_BREACHED")).containsExactly("Time is over: Update bank sheet");
        assertThat(getJson("/api/v1/tasks?view=TODAY", asha.token).get("content").findValuesAsString("id")).contains(id);
        assertThat(getJson("/api/v1/tasks?view=LATE", admin.token).get("content").findValuesAsString("id")).contains(id);

        // 2 working hours later: the Super Admin; running again sends nothing new.
        jdbc.update("update task set escalate_at = ? where id = ?::uuid", java.sql.Timestamp.from(now.minusSeconds(10)), id);
        taskService.colours(now);
        taskService.colours(now);
        assertThat(titles(ownerId, "TASK_BREACHED")).filteredOn(t -> t.contains("Update bank sheet"))
                .containsExactly("Still not finished: Update bank sheet");
        assertThat(titles(admin.id, "TASK_BREACHED")).hasSize(1);
    }

    @Test
    void checklistAndTypes() throws Exception {
        TestUser asha = user("EMPLOYEE", null);
        String id = created(owner, Map.of("title", "Open account", "assigneeIds", List.of(asha.id), "tatHours", 4,
                "checklist", List.of("Form", "Photo"))).get(0).get("id").asString();
        String item = getJson("/api/v1/tasks/" + id, asha.token).get("checklist").get(0).get("id").asString();
        send(patch("/api/v1/tasks/" + id + "/checklist/" + item), asha.token, Map.of("done", true))
                .andExpect(status().isOk()).andExpect(jsonPath("$.checklist[0].done").value(true));

        JsonNode type = json.readTree(send(post("/api/v1/task-types"), owner, Map.of("name", "Courier " + SEQ.incrementAndGet(),
                "usualHours", 1.5)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        assertThat(type.get("defaultTatMin").asInt()).isEqualTo(90);
    }

    // ------------------------------------------------------------------------------------------ helpers

    private String sla(String id) {
        return jdbc.queryForObject("select sla_state from task where id = ?::uuid", String.class, id);
    }

    private List<String> titles(UUID user, String event) {
        return jdbc.queryForList("select title from notification where user_id = ? and event = ? order by created_at",
                String.class, user, event);
    }

    private static String id(JsonNode list, String name) {
        for (JsonNode n : list) {
            if (n.get("name").asString().equals(name)) {
                return n.get("id").asString();
            }
        }
        throw new AssertionError(name);
    }

    record TestUser(UUID id, String token, String mobile, String password, String email) {
    }

    private TestUser user(String role, UUID reportsTo) throws Exception {
        int n = SEQ.incrementAndGet();
        String mobile = "82" + String.format("%08d", n);
        String email = "task" + n + "@test.local";
        String password = "password-" + n;
        Map<String, Object> body = new HashMap<>(Map.of("name", "Task " + role + " " + n, "mobile", mobile, "email", email,
                "role", role, "password", password));
        if (reportsTo != null) {
            body.put("reportsTo", reportsTo);
        }
        UUID id = UUID.fromString(json.readTree(send(post("/api/v1/users"), owner, body).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("id").asString());
        return new TestUser(id, auth.login(mobile, password, email), mobile, password, email);
    }

    private JsonNode created(String token, Map<String, Object> body) throws Exception {
        return json.readTree(send(post("/api/v1/tasks"), token, body).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
    }

    private JsonNode created(String token, Map<String, Object> body, int expected) throws Exception {
        return json.readTree(send(post("/api/v1/tasks"), token, body).andExpect(status().is(expected))
                .andReturn().getResponse().getContentAsString());
    }

    private ResultActions action(String id, String what, String token, Object body) throws Exception {
        MockHttpServletRequestBuilder req = post("/api/v1/tasks/" + id + "/" + what).with(bearer(token));
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        return mvc.perform(req);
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
