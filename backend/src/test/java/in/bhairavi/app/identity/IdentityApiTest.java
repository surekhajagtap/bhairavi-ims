package in.bhairavi.app.identity;

import static in.bhairavi.app.support.AuthClient.bearer;
import static in.bhairavi.app.support.AuthClient.freshIp;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import jakarta.servlet.http.Cookie;

import in.bhairavi.app.support.AuthClient;
import in.bhairavi.app.support.IntegrationTest;
import in.bhairavi.app.support.TestOtpSender;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** AUTH-01..05, AUD-01/03 and the week 1 definition of done for identity. */
class IdentityApiTest extends IntegrationTest {

    private static final AtomicInteger SEQ = new AtomicInteger(100);

    @Autowired
    MockMvc mvc;
    @Autowired
    JsonMapper json;
    @Autowired
    TestOtpSender otp;
    @Autowired
    JdbcTemplate jdbc;

    AuthClient auth;
    String ownerToken;

    @BeforeEach
    void setUp() throws Exception {
        auth = new AuthClient(mvc, json, otp);
        ownerToken = auth.loginOwner();
    }

    // ------------------------------------------------------------------------------------------ AUTH-01 login

    @Test
    void newDeviceNeedsEmailOtpThenTheDeviceIsTrusted() throws Exception {
        String device = AuthClient.newDeviceId();
        JsonNode first = auth.post("/api/v1/auth/login", Map.of("login", OWNER_EMAIL, "password",
                OWNER_PASSWORD_LOGIN, "deviceId", device, "clientType", "MOBILE"));
        assertThat(first.get("status").asString()).isEqualTo("OTP_REQUIRED");
        assertThat(first.get("otpSentTo").asString()).isEqualTo("o***@test.local");
        assertThat(first.get("accessToken").isNull()).isTrue();

        String code = otp.lastCode(OWNER_EMAIL);
        String wrong = code.equals("000000") ? "111111" : "000000";
        postJson("/api/v1/auth/otp/verify", Map.of("challengeId", first.get("otpChallengeId").asString(),
                "code", wrong, "deviceId", device, "clientType", "MOBILE"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("OTP_INVALID"));

        JsonNode session = auth.post("/api/v1/auth/otp/verify", Map.of("challengeId",
                first.get("otpChallengeId").asString(), "code", code, "deviceId", device, "clientType", "MOBILE"));
        assertThat(session.get("status").asString()).isEqualTo("OK");
        assertThat(session.get("accessToken").asString()).isNotBlank();
        assertThat(session.get("refreshToken").asString()).isNotBlank();

        JsonNode again = auth.post("/api/v1/auth/login", Map.of("login", OWNER_EMAIL, "password",
                OWNER_PASSWORD_LOGIN, "deviceId", device, "clientType", "MOBILE"));
        assertThat(again.get("status").asString()).isEqualTo("OK");
    }

    @Test
    void loginAcceptsMobileWithCountryCode() throws Exception {
        JsonNode s = auth.loginSession("+91 98000 00001", OWNER_PASSWORD_LOGIN, OWNER_EMAIL,
                AuthClient.newDeviceId(), "MOBILE");
        assertThat(s.get("user").get("role").asString()).isEqualTo("SUPER_ADMIN");
    }

    @Test
    void wrongPasswordIsRejectedAndAudited() throws Exception {
        postJson("/api/v1/auth/login", Map.of("login", OWNER_MOBILE, "password", "nope-nope",
                "deviceId", AuthClient.newDeviceId(), "clientType", "MOBILE"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        Long failed = jdbc.queryForObject("select count(*) from audit_log where action = 'LOGIN_FAILED'"
                + " and after_json->>'reason' = 'bad credentials'", Long.class);
        assertThat(failed).isPositive();
    }

    @Test
    void sixthAttemptWithin15MinutesIsRateLimited() throws Exception {
        String login = "nobody" + SEQ.incrementAndGet() + "@test.local";
        for (int i = 0; i < 5; i++) {
            postJson("/api/v1/auth/login", Map.of("login", login, "password", "wrong-pass",
                    "deviceId", AuthClient.newDeviceId(), "clientType", "WEB"))
                    .andExpect(status().isUnauthorized());
        }
        postJson("/api/v1/auth/login", Map.of("login", login, "password", "wrong-pass",
                "deviceId", AuthClient.newDeviceId(), "clientType", "WEB"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("TOO_MANY_ATTEMPTS"));
    }

    @Test
    void invalidRequestBodyListsFields() throws Exception {
        postJson("/api/v1/auth/login", Map.of("login", "", "password", "x", "deviceId", "short"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    // ------------------------------------------------------------------------------------------ AUTH-04 tokens

    @Test
    void refreshRotatesAndReusingAnOldTokenEndsAllSessions() throws Exception {
        JsonNode s = auth.loginSession(OWNER_MOBILE, OWNER_PASSWORD_LOGIN, OWNER_EMAIL, AuthClient.newDeviceId(),
                "MOBILE");
        String first = s.get("refreshToken").asString();

        JsonNode rotated = auth.post("/api/v1/auth/refresh", Map.of("refreshToken", first));
        String second = rotated.get("refreshToken").asString();
        assertThat(second).isNotEqualTo(first);
        assertThat(rotated.get("accessToken").asString()).isNotBlank();

        postJson("/api/v1/auth/refresh", Map.of("refreshToken", first))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("REFRESH_TOKEN_REUSED"));
        postJson("/api/v1/auth/refresh", Map.of("refreshToken", second))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void webClientsGetTheRefreshTokenOnlyAsAnHttpOnlyCookie() throws Exception {
        String device = AuthClient.newDeviceId();
        auth.loginSession(OWNER_MOBILE, OWNER_PASSWORD_LOGIN, OWNER_EMAIL, device, "WEB"); // trust device
        MvcResult res = postJson("/api/v1/auth/login", Map.of("login", OWNER_MOBILE, "password",
                OWNER_PASSWORD_LOGIN, "deviceId", device, "clientType", "WEB"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.refreshToken").doesNotExist())
                .andExpect(cookie().httpOnly("bh_rt", true))
                .andExpect(cookie().path("bh_rt", "/api/v1/auth"))
                .andExpect(cookie().sameSite("bh_rt", "Strict"))
                .andReturn();
        Cookie rt = res.getResponse().getCookie("bh_rt");

        mvc.perform(post("/api/v1/auth/refresh").cookie(rt).with(freshIp()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(cookie().exists("bh_rt"));
    }

    @Test
    void webSessionEndsAfter30MinutesIdle() throws Exception {
        String device = AuthClient.newDeviceId();
        auth.loginSession(OWNER_MOBILE, OWNER_PASSWORD_LOGIN, OWNER_EMAIL, device, "WEB");
        MvcResult res = postJson("/api/v1/auth/login", Map.of("login", OWNER_MOBILE, "password",
                OWNER_PASSWORD_LOGIN, "deviceId", device, "clientType", "WEB")).andReturn();
        Cookie rt = res.getResponse().getCookie("bh_rt");
        try (Connection c = ownerConnection(); PreparedStatement ps = c.prepareStatement(
                "update refresh_token set last_used_at = now() - interval '31 minutes' where device_id = ?")) {
            ps.setString(1, device);
            ps.executeUpdate();
        }
        mvc.perform(post("/api/v1/auth/refresh").cookie(rt).with(freshIp()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("SESSION_EXPIRED"));
    }

    @Test
    void logoutRevokesTheRefreshToken() throws Exception {
        JsonNode s = auth.loginSession(OWNER_MOBILE, OWNER_PASSWORD_LOGIN, OWNER_EMAIL, AuthClient.newDeviceId(),
                "MOBILE");
        String rt = s.get("refreshToken").asString();
        mvc.perform(post("/api/v1/auth/logout").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("refreshToken", rt))))
                .andExpect(status().isNoContent());
        postJson("/api/v1/auth/refresh", Map.of("refreshToken", rt)).andExpect(status().isUnauthorized());
    }

    @Test
    void garbageOrMissingAccessTokenIsUnauthenticated() throws Exception {
        mvc.perform(get("/api/v1/me")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        mvc.perform(get("/api/v1/me").with(bearer("not.a.jwt"))).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    // ------------------------------------------------------------------------------------------ AUTH-02 rights

    @Test
    void superAdminSeesEveryMenu() throws Exception {
        JsonNode me = getJson("/api/v1/me", ownerToken);
        assertThat(me.get("role").asString()).isEqualTo("SUPER_ADMIN");
        assertThat(keys(me.get("menu"))).contains("users", "settings", "audit", "investors", "cheques");
        assertThat(me.toString()).doesNotContain("password");
    }

    /** Week 1 definition of done: an employee with limited rights sees only those menus. */
    @Test
    void newEmployeeGetsRoleDefaultsAndSeesOnlyThoseMenus() throws Exception {
        TestUser emp = createUser("EMPLOYEE", null);

        JsonNode me = getJson("/api/v1/me", emp.token);
        assertThat(keys(me.get("menu"))).containsExactly("home", "tasks", "attendance");
        assertThat(codes(me.get("permissions")))
                .contains("TASK:VIEW", "ATTENDANCE:MARK")
                .doesNotContain("INVESTOR:VIEW", "USER:VIEW", "AUDIT:VIEW");
        assertThat(scopeOf(me.get("permissions"), "TASK:VIEW")).isEqualTo("OWN");

        mvc.perform(get("/api/v1/users").with(bearer(emp.token)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void grantingRightsChangesTheMenuAfterTheNextLogin() throws Exception {
        TestUser emp = createUser("EMPLOYEE", null);
        sendJson(put("/api/v1/users/{id}/permissions", emp.id), ownerToken, Map.of("permissions", List.of(
                Map.of("code", "INVESTOR:VIEW", "scope", "OWN"),
                Map.of("code", "TASK:VIEW"))))
                .andExpect(status().isOk());

        JsonNode me = getJson("/api/v1/me", auth.login(emp.mobile, emp.password, emp.email));
        assertThat(keys(me.get("menu"))).containsExactly("home", "investors", "tasks");
    }

    @Test
    void rightsCannotExceedTheRole() throws Exception {
        TestUser emp = createUser("EMPLOYEE", null);
        sendJson(put("/api/v1/users/{id}/permissions", emp.id), ownerToken,
                Map.of("permissions", List.of(Map.of("code", "INVESTOR:VIEW", "scope", "ALL"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PERMISSION_NOT_ALLOWED"));
        sendJson(put("/api/v1/users/{id}/permissions", emp.id), ownerToken,
                Map.of("permissions", List.of(Map.of("code", "AUDIT:VIEW"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PERMISSION_NOT_ALLOWED"));
    }

    @Test
    void bulkApplySetsTheSameRightsForSeveralUsers() throws Exception {
        TestUser a = createUser("EMPLOYEE", null);
        TestUser b = createUser("EMPLOYEE", null);
        sendJson(post("/api/v1/users/permissions/bulk"), ownerToken, Map.of("userIds", List.of(a.id, b.id),
                "permissions", List.of(Map.of("code", "PAYOUT:VIEW"), Map.of("code", "TASK:VIEW"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.updated").value(2));
        for (TestUser u : List.of(a, b)) {
            JsonNode detail = getJson("/api/v1/users/" + u.id, ownerToken);
            List<String> granted = new ArrayList<>();
            detail.get("permissions").forEach(r -> {
                if (r.get("granted").asBoolean()) {
                    granted.add(r.get("code").asString());
                }
            });
            assertThat(granted).containsExactlyInAnyOrder("PAYOUT:VIEW", "TASK:VIEW");
        }
    }

    @Test
    void adminManagesOnlyEmployeesAndManagersAndOnlyIfGranted() throws Exception {
        TestUser admin = createUser("ADMIN", null);
        TestUser emp = createUser("EMPLOYEE", null);
        Map<String, Object> rights = Map.of("permissions", List.of(Map.of("code", "TASK:VIEW")));

        sendJson(put("/api/v1/users/{id}/permissions", emp.id), admin.token, rights)
                .andExpect(status().isForbidden()); // "if granted": not ticked by default

        sendJson(put("/api/v1/users/{id}/permissions", admin.id), ownerToken, Map.of("permissions", List.of(
                Map.of("code", "USER:VIEW"), Map.of("code", "USER:PERMISSIONS"))))
                .andExpect(status().isOk());
        String adminToken = auth.login(admin.mobile, admin.password, admin.email);

        sendJson(put("/api/v1/users/{id}/permissions", emp.id), adminToken, rights).andExpect(status().isOk());
        TestUser otherAdmin = createUser("ADMIN", null);
        sendJson(put("/api/v1/users/{id}/permissions", otherAdmin.id), adminToken, rights)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ROLE_NOT_ALLOWED"));
        sendJson(put("/api/v1/users/{id}/permissions", admin.id), adminToken, rights)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("CANNOT_CHANGE_SELF"));
    }

    @Test
    void createUserValidatesMobileUniquenessAndReportsTo() throws Exception {
        TestUser emp = createUser("EMPLOYEE", null);
        Map<String, Object> dup = newUserBody("EMPLOYEE", null);
        dup.put("mobile", emp.mobile);
        sendJson(post("/api/v1/users"), ownerToken, dup)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("MOBILE_TAKEN"));

        Map<String, Object> bad = newUserBody("EMPLOYEE", null);
        bad.put("mobile", "12345");
        sendJson(post("/api/v1/users"), ownerToken, bad)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("MOBILE_INVALID"));

        sendJson(post("/api/v1/users"), ownerToken, newUserBody("EMPLOYEE", emp.id))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("REPORTS_TO_INVALID"));

        TestUser manager = createUser("MANAGER", null);
        TestUser member = createUser("EMPLOYEE", manager.id);
        assertThat(getJson("/api/v1/users/" + member.id, ownerToken).get("user").get("reportsTo").asString())
                .isEqualTo(manager.id.toString());
    }

    // ------------------------------------------------------------------------------------------ AUTH-05

    @Test
    void deactivatedUserCannotLogInOrRefresh() throws Exception {
        TestUser emp = createUser("EMPLOYEE", null);
        String device = AuthClient.newDeviceId();
        JsonNode s = auth.loginSession(emp.mobile, emp.password, emp.email, device, "MOBILE");

        mvc.perform(post("/api/v1/users/{id}/deactivate", emp.id).with(bearer(ownerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        postJson("/api/v1/auth/login", Map.of("login", emp.mobile, "password", emp.password,
                "deviceId", device, "clientType", "MOBILE"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("USER_INACTIVE"));
        postJson("/api/v1/auth/refresh", Map.of("refreshToken", s.get("refreshToken").asString()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void onlyTheSuperAdminCanDeactivate() throws Exception {
        TestUser admin = createUser("ADMIN", null);
        TestUser emp = createUser("EMPLOYEE", null);
        mvc.perform(post("/api/v1/users/{id}/deactivate", emp.id).with(bearer(admin.token)))
                .andExpect(status().isForbidden());
    }

    // ------------------------------------------------------------------------------------------ audit

    @Test
    void userUpdateIsAuditedWithBeforeAndAfter() throws Exception {
        TestUser emp = createUser("EMPLOYEE", null);
        sendJson(patch("/api/v1/users/{id}", emp.id), ownerToken, Map.of("name", "Renamed Person",
                "mobile", emp.mobile, "email", emp.email))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Renamed Person"));

        Map<String, Object> row = jdbc.queryForMap("""
                select actor_id, before_json->>'name' as before_name, after_json->>'name' as after_name,
                       after_json::text as after
                from audit_log where entity_type = 'USER' and entity_id = ? and action = 'UPDATE'
                """, emp.id);
        assertThat(row.get("before_name")).isEqualTo(emp.name);
        assertThat(row.get("after_name")).isEqualTo("Renamed Person");
        assertThat(row.get("actor_id")).isNotNull();
        assertThat((String) row.get("after")).doesNotContain("password");
    }

    @Test
    void superAdminSearchesTheActivityLog() throws Exception {
        TestUser emp = createUser("EMPLOYEE", null);
        JsonNode page = getJson("/api/v1/audit-log?entity=USER&entityId=" + emp.id + "&action=CREATE", ownerToken);
        assertThat(page.get("totalElements").asLong()).isEqualTo(1);
        assertThat(page.get("content").get(0).get("after").get("name").asString()).isEqualTo(emp.name);

        mvc.perform(get("/api/v1/audit-log").with(bearer(emp.token))).andExpect(status().isForbidden());
    }

    // ------------------------------------------------------------------------------------------ 403 per endpoint

    /** CLAUDE.md: every endpoint has a test that a user without the permission gets 403. */
    @Test
    void everyProtectedEndpointRefusesAUserWithoutRights() throws Exception {
        TestUser emp = createUser("EMPLOYEE", null);
        sendJson(put("/api/v1/users/{id}/permissions", emp.id), ownerToken, Map.of("permissions", List.of()))
                .andExpect(status().isOk());
        String token = auth.login(emp.mobile, emp.password, emp.email);
        UUID any = UUID.randomUUID();
        // Valid bodies, so the permission check (not validation) decides the answer.
        String createBody = json.writeValueAsString(newUserBody("EMPLOYEE", null));
        String patchBody = json.writeValueAsString(Map.of("name", "X", "mobile", "9700000000", "email", "x@test.local"));
        String rightsBody = json.writeValueAsString(Map.of("permissions", List.of()));
        String bulkBody = json.writeValueAsString(Map.of("userIds", List.of(any), "permissions", List.of()));

        List<MockHttpServletRequestBuilder> requests = List.of(
                get("/api/v1/users"),
                post("/api/v1/users").contentType(MediaType.APPLICATION_JSON).content(createBody),
                get("/api/v1/users/{id}", any),
                patch("/api/v1/users/{id}", any).contentType(MediaType.APPLICATION_JSON).content(patchBody),
                put("/api/v1/users/{id}/permissions", any).contentType(MediaType.APPLICATION_JSON).content(rightsBody),
                post("/api/v1/users/permissions/bulk").contentType(MediaType.APPLICATION_JSON).content(bulkBody),
                post("/api/v1/users/{id}/deactivate", any),
                get("/api/v1/permissions/catalog?role=EMPLOYEE"),
                get("/api/v1/audit-log"),
                get("/api/v1/files/{id}/url", any));
        for (MockHttpServletRequestBuilder r : requests) {
            mvc.perform(r.with(bearer(token)))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        }
        mvc.perform(get("/api/v1/me").with(bearer(token))).andExpect(status().isOk());
    }

    // ------------------------------------------------------------------------------------------ helpers

    record TestUser(UUID id, String name, String mobile, String email, String password, String token) {
    }

    private TestUser createUser(String role, UUID reportsTo) throws Exception {
        Map<String, Object> body = newUserBody(role, reportsTo);
        JsonNode created = json.readTree(sendJson(post("/api/v1/users"), ownerToken, body)
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
        String mobile = (String) body.get("mobile");
        String email = (String) body.get("email");
        String password = (String) body.get("password");
        return new TestUser(UUID.fromString(created.get("id").asString()), (String) body.get("name"), mobile, email,
                password, auth.login(mobile, password, email));
    }

    private static Map<String, Object> newUserBody(String role, UUID reportsTo) {
        int n = SEQ.incrementAndGet();
        Map<String, Object> body = new java.util.HashMap<>();
        body.put("name", "Staff " + n);
        body.put("mobile", "97" + String.format("%08d", n));
        body.put("email", "staff" + n + "@test.local");
        body.put("role", role);
        body.put("password", "password-" + n);
        if (reportsTo != null) {
            body.put("reportsTo", reportsTo.toString());
        }
        return body;
    }

    private ResultActions postJson(String path, Object body) throws Exception {
        return mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)).with(freshIp()));
    }

    private ResultActions sendJson(MockHttpServletRequestBuilder req, String token, Object body) throws Exception {
        return mvc.perform(req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body))
                .with(bearer(token)));
    }

    private JsonNode getJson(String path, String token) throws Exception {
        return json.readTree(mvc.perform(get(path).with(bearer(token)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    private static List<String> keys(JsonNode menu) {
        List<String> out = new ArrayList<>();
        menu.forEach(m -> out.add(m.get("key").asString()));
        return out;
    }

    private static List<String> codes(JsonNode perms) {
        List<String> out = new ArrayList<>();
        perms.forEach(p -> out.add(p.get("code").asString()));
        return out;
    }

    private static String scopeOf(JsonNode perms, String code) {
        for (JsonNode p : perms) {
            if (p.get("code").asString().equals(code)) {
                return p.get("scope").asString();
            }
        }
        return null;
    }
}
