package in.bhairavi.app.employee;

import static in.bhairavi.app.support.AuthClient.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import in.bhairavi.app.support.AuthClient;
import in.bhairavi.app.support.IntegrationTest;
import in.bhairavi.app.support.TestOtpSender;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Employees: EMP-01 (create with login), EMP-02 (own details and salary), EMP-03 (list with salary). */
class EmployeeApiTest extends IntegrationTest {

    private static final AtomicInteger SEQ = new AtomicInteger(0);
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};
    private static final long SALARY = 25_000L * 100;

    @Autowired
    MockMvc mvc;
    @Autowired
    JsonMapper json;
    @Autowired
    TestOtpSender otp;
    @Autowired
    JdbcTemplate jdbc;

    AuthClient auth;
    String owner;

    @BeforeEach
    void setUp() throws Exception {
        auth = new AuthClient(mvc, json, otp);
        owner = auth.loginOwner();
    }

    @Test
    void ownerCreatesAnEmployeeWithLoginAndSalary() throws Exception {
        Map<String, Object> body = employeeBody("EMPLOYEE");
        JsonNode created = json.readTree(send(post("/api/v1/employees"), owner, body)
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        assertThat(created.get("salary").asLong()).isEqualTo(SALARY);
        assertThat(created.get("joiningDate").asString()).isEqualTo("2026-12-01");
        assertThat(created.get("role").asString()).isEqualTo("EMPLOYEE");

        JsonNode list = getJson("/api/v1/employees", owner);
        assertThat(list.findValuesAsString("id")).contains(created.get("id").asString());
        list.forEach(e -> assertThat(e.get("role").asString()).isNotEqualTo("SUPER_ADMIN"));

        // The login works, and the employee sees their own salary (EMP-02) but not the list.
        String token = login(body);
        JsonNode me = getJson("/api/v1/me/employee", token);
        assertThat(me.get("salary").asLong()).isEqualTo(SALARY);
        assertThat(me.get("salaryVisible").asBoolean()).isTrue();
        mvc.perform(get("/api/v1/employees").with(bearer(token))).andExpect(status().isForbidden());

        assertThat(jdbc.queryForObject("select count(*) from audit_log where entity_type = 'EMPLOYEE' and action = 'CREATE' "
                + "and after_json->>'salary' = ?", Long.class, String.valueOf(SALARY))).isPositive();
    }

    @Test
    void salaryIsHiddenWithoutTheSalaryRight() throws Exception {
        String emp = createdId(employeeBody("EMPLOYEE"));
        Map<String, Object> adminBody = employeeBody("ADMIN");
        String admin = createdId(adminBody);
        send(put("/api/v1/users/{id}/permissions", admin), owner,
                Map.of("permissions", List.of(Map.of("code", "EMPLOYEE:VIEW")))).andExpect(status().isOk());
        String token = login(adminBody);
        JsonNode one = getJson("/api/v1/employees/" + emp, token);
        assertThat(one.get("salary").isNull()).isTrue();
        assertThat(one.get("salaryVisible").asBoolean()).isFalse();

        // With edit but no salary right, saving keeps the stored salary.
        send(put("/api/v1/users/{id}/permissions", admin), owner, Map.of("permissions", List.of(
                Map.of("code", "EMPLOYEE:VIEW"), Map.of("code", "EMPLOYEE:EDIT")))).andExpect(status().isOk());
        String editor = login(adminBody);
        send(patch("/api/v1/employees/" + emp), editor, Map.of("name", one.get("name").asString(),
                "mobile", one.get("mobile").asString(), "email", one.get("email").asString(), "address", "New address"))
                .andExpect(status().isOk());
        assertThat(getJson("/api/v1/employees/" + emp, owner).get("salary").asLong()).isEqualTo(SALARY);
    }

    @Test
    void createFollowsTheRoleRules() throws Exception {
        Map<String, Object> adminBody = employeeBody("ADMIN");
        String admin = createdId(adminBody);
        String token = login(adminBody);
        // Admins may create employees only if granted (PRD "if granted"); then only Managers and Employees.
        send(post("/api/v1/employees"), token, employeeBody("EMPLOYEE")).andExpect(status().isForbidden());
        send(put("/api/v1/users/{id}/permissions", admin), owner, Map.of("permissions", List.of(
                Map.of("code", "EMPLOYEE:CREATE"), Map.of("code", "EMPLOYEE:VIEW")))).andExpect(status().isOk());
        String granted = login(adminBody);
        send(post("/api/v1/employees"), granted, employeeBody("EMPLOYEE")).andExpect(status().isCreated());
        send(post("/api/v1/employees"), granted, employeeBody("ADMIN"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ROLE_NOT_ALLOWED"));
    }

    @Test
    void updateChangesLoginAndProfile() throws Exception {
        String id = createdId(employeeBody("EMPLOYEE"));
        int n = SEQ.incrementAndGet();
        Map<String, Object> change = new HashMap<>(Map.of("name", "Renamed " + n, "mobile", "93" + String.format("%08d", n),
                "email", "renamed" + n + "@test.local", "salary", 30_000L * 100, "joiningDate", "2026-11-15"));
        JsonNode updated = json.readTree(send(patch("/api/v1/employees/" + id), owner, change)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(updated.get("name").asString()).isEqualTo("Renamed " + n);
        assertThat(updated.get("salary").asLong()).isEqualTo(3_000_000L);
        send(patch("/api/v1/employees/" + id), owner, Map.of("name", "X", "mobile", "9312345678",
                "email", "x@test.local", "salary", -1)).andExpect(status().isBadRequest());
    }

    @Test
    void photoUploadBecomesTheProfilePhotoAndDocumentsStayPrivate() throws Exception {
        Map<String, Object> aBody = employeeBody("EMPLOYEE");
        String a = createdId(aBody);
        Map<String, Object> bBody = employeeBody("EMPLOYEE");
        createdId(bBody);
        JsonNode photo = json.readTree(mvc.perform(multipart("/api/v1/employees/" + a + "/documents")
                .file(new MockMultipartFile("file", "me.png", "image/png", PNG)).param("docType", "photo")
                .with(bearer(owner))).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        assertThat(getJson("/api/v1/employees/" + a, owner).get("photoFileId").asString()).isEqualTo(photo.get("id").asString());
        mvc.perform(multipart("/api/v1/employees/" + a + "/documents")
                .file(new MockMultipartFile("file", "x.pdf", "application/pdf", "%PDF-1.7".getBytes(StandardCharsets.US_ASCII)))
                .param("docType", "PAYSLIP").with(bearer(owner)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("EMPLOYEE_DOC_TYPE_INVALID"));

        String file = "/api/v1/files/" + photo.get("id").asString() + "/url";
        mvc.perform(get(file).with(bearer(login(aBody)))).andExpect(status().isOk()); // own document
        mvc.perform(get(file).with(bearer(login(bBody)))).andExpect(status().isNotFound()); // a colleague's
    }

    @Test
    void theOwnerIsNotAnEmployeeRecord() throws Exception {
        JsonNode me = getJson("/api/v1/me", owner);
        mvc.perform(get("/api/v1/employees/" + me.get("id").asString()).with(bearer(owner)))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("EMPLOYEE_NOT_FOUND"));
    }

    @Test
    void everyEndpointNeedsItsPermission() throws Exception {
        Map<String, Object> plainBody = employeeBody("EMPLOYEE");
        String plain = createdId(plainBody);
        String token = login(plainBody);
        List<AbstractMockHttpServletRequestBuilder<?>> calls = List.of(
                get("/api/v1/employees"),
                body(post("/api/v1/employees"), employeeBody("EMPLOYEE")),
                get("/api/v1/employees/" + plain),
                body(patch("/api/v1/employees/" + plain), Map.of("name", "X", "mobile", "9312345678", "email", "x@t.local")),
                get("/api/v1/employees/" + plain + "/documents"),
                multipart("/api/v1/employees/" + plain + "/documents")
                        .file(new MockMultipartFile("file", "a.png", "image/png", PNG)).param("docType", "PHOTO"));
        for (AbstractMockHttpServletRequestBuilder<?> call : calls) {
            mvc.perform(call.with(bearer(token))).andExpect(status().isForbidden());
        }
        mvc.perform(get("/api/v1/me/employee").with(bearer(token))).andExpect(status().isOk());
    }

    // ------------------------------------------------------------------------------------------ helpers

    private static Map<String, Object> employeeBody(String role) {
        int n = SEQ.incrementAndGet();
        Map<String, Object> b = new HashMap<>();
        b.put("name", "Employee " + n);
        b.put("mobile", "93" + String.format("%08d", 500 + n));
        b.put("email", "emp" + n + "@test.local");
        b.put("role", role);
        b.put("password", "password-" + n);
        b.put("joiningDate", "2026-12-01");
        b.put("salary", SALARY);
        b.put("address", "Lohoner");
        return b;
    }

    private String createdId(Map<String, Object> body) throws Exception {
        return json.readTree(send(post("/api/v1/employees"), owner, body).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("id").asString();
    }

    private String login(Map<String, Object> body) throws Exception {
        return auth.login((String) body.get("mobile"), (String) body.get("password"), (String) body.get("email"));
    }

    private MockHttpServletRequestBuilder body(MockHttpServletRequestBuilder req, Object body) throws Exception {
        return req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
    }

    private ResultActions send(MockHttpServletRequestBuilder req, String token, Object body) throws Exception {
        return mvc.perform(body(req, body).with(bearer(token)));
    }

    private JsonNode getJson(String path, String token) throws Exception {
        return json.readTree(mvc.perform(get(path).with(bearer(token)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    static UUID uuid(String s) {
        return UUID.fromString(s);
    }
}
