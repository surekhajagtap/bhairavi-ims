package in.bhairavi.app.settings;

import static in.bhairavi.app.support.AuthClient.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.LocalDate;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Firm and office settings, alert timing and holidays (ATT-01, LV-03, NTF-03). */
class SettingsApiTest extends IntegrationTest {

    private static final AtomicInteger SEQ = new AtomicInteger(500);
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};
    private static final byte[] PDF = "%PDF-1.7\n%%EOF".getBytes(StandardCharsets.US_ASCII);

    @Autowired
    MockMvc mvc;
    @Autowired
    JsonMapper json;
    @Autowired
    TestOtpSender otp;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    SettingsFacade facade;

    AuthClient auth;
    String owner;

    @BeforeEach
    void setUp() throws Exception {
        auth = new AuthClient(mvc, json, otp);
        owner = auth.loginOwner();
    }

    @Test
    void firmRowExistsWithTheFirmName() throws Exception {
        mvc.perform(get("/api/v1/settings/firm").with(bearer(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").isNotEmpty());
    }

    @Test
    void superAdminUpdatesFirmDetailsWithLogoStampAndSignature() throws Exception {
        UUID logo = upload(PNG, "logo.png");
        UUID stamp = upload(PNG, "stamp.png");
        UUID sign = upload(PNG, "sign.png");
        send(put("/api/v1/settings/firm"), owner, firmBody(logo, stamp, sign))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Bhairavi Investor's"))
                .andExpect(jsonPath("$.address").value("Lohoner, Nashik"))
                .andExpect(jsonPath("$.logoFileId").value(logo.toString()));
        assertThat(facade.firm().signatureFileId()).isEqualTo(sign);
    }

    @Test
    void logoMustBeAnUploadedImage() throws Exception {
        UUID pdf = upload(PDF, "logo.pdf");
        send(put("/api/v1/settings/firm"), owner, firmBody(pdf, null, null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("SETTINGS_FILE_INVALID"));
        send(put("/api/v1/settings/firm"), owner, firmBody(UUID.randomUUID(), null, null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("SETTINGS_FILE_INVALID"));
    }

    @Test
    void superAdminSetsOfficeLocationHoursAndAlertTimes() throws Exception {
        send(put("/api/v1/settings/office"), owner, officeBody("10:00", "19:00", List.of("SUNDAY")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.radiusM").value(100))
                .andExpect(jsonPath("$.officeStart").value("10:00:00"))
                .andExpect(jsonPath("$.weeklyOff[0]").value("SUNDAY"))
                .andExpect(jsonPath("$.alertLeadDays").value(2))
                .andExpect(jsonPath("$.configured").value(true));

        OfficeSettings office = facade.office();
        assertThat(office.officeLat()).isEqualByComparingTo("20.437500");
        assertThat(office.weeklyOff()).containsExactly(DayOfWeek.SUNDAY);
        assertThat(office.graceMin()).isEqualTo(10);

        Long audited = jdbc.queryForObject("select count(*) from audit_log where entity_type = 'FIRM_SETTINGS'"
                + " and action = 'UPDATE' and after_json->>'radiusM' = '100'", Long.class);
        assertThat(audited).isPositive();
    }

    @Test
    void officeHoursAndWeeklyOffAreValidated() throws Exception {
        send(put("/api/v1/settings/office"), owner, officeBody("19:00", "10:00", List.of()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("OFFICE_HOURS_INVALID"));
        send(put("/api/v1/settings/office"), owner, officeBody("10:00", "19:00",
                List.of("MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY", "SATURDAY", "SUNDAY")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("WEEKLY_OFF_INVALID"));
        Map<String, Object> bad = officeBody("10:00", "19:00", List.of());
        bad.put("officeLat", 120);
        send(put("/api/v1/settings/office"), owner, bad)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void holidaysAreAddedListedAndSoftDeleted() throws Exception {
        LocalDate diwali = LocalDate.of(2027, 10, 29);
        JsonNode created = json.readTree(send(post("/api/v1/holidays"), owner,
                Map.of("date", diwali.toString(), "name", "Diwali"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
        UUID id = UUID.fromString(created.get("id").asString());

        send(post("/api/v1/holidays"), owner, Map.of("date", diwali.toString(), "name", "Again"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("HOLIDAY_EXISTS"));

        mvc.perform(get("/api/v1/holidays?year=2027").with(bearer(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.name == 'Diwali')].date").value("2027-10-29"));
        assertThat(facade.isHoliday(diwali)).isTrue();
        assertThat(facade.holidaysBetween(diwali.minusDays(1), diwali.plusDays(1))).containsExactly(diwali);

        mvc.perform(delete("/api/v1/holidays/{id}", id).with(bearer(owner))).andExpect(status().isNoContent());
        assertThat(facade.isHoliday(diwali)).isFalse();
        send(post("/api/v1/holidays"), owner, Map.of("date", diwali.toString(), "name", "Diwali"))
                .andExpect(status().isCreated());
        Long deletes = jdbc.queryForObject("select count(*) from audit_log where entity_type = 'HOLIDAY'"
                + " and entity_id = ? and action = 'DELETE'", Long.class, id);
        assertThat(deletes).isEqualTo(1);
    }

    @Test
    void adminCanViewButNotChangeSettings() throws Exception {
        String admin = createUser("ADMIN");
        mvc.perform(get("/api/v1/settings/office").with(bearer(admin))).andExpect(status().isOk());
        mvc.perform(get("/api/v1/holidays").with(bearer(admin))).andExpect(status().isOk());

        List<MockHttpServletRequestBuilder> writes = List.of(
                put("/api/v1/settings/firm").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(firmBody(null, null, null))),
                put("/api/v1/settings/office").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(officeBody("10:00", "19:00", List.of()))),
                post("/api/v1/holidays").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("date", "2027-01-26", "name", "Republic Day"))),
                delete("/api/v1/holidays/{id}", UUID.randomUUID()));
        for (MockHttpServletRequestBuilder w : writes) {
            mvc.perform(w.with(bearer(admin))).andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        }
    }

    @Test
    void employeeCannotSeeSettings() throws Exception {
        String emp = createUser("EMPLOYEE");
        for (String path : List.of("/api/v1/settings/firm", "/api/v1/settings/office", "/api/v1/holidays")) {
            mvc.perform(get(path).with(bearer(emp))).andExpect(status().isForbidden());
        }
    }

    // ------------------------------------------------------------------------------------------ helpers

    private Map<String, Object> firmBody(UUID logo, UUID stamp, UUID sign) {
        Map<String, Object> b = new HashMap<>();
        b.put("name", "Bhairavi Investor's");
        b.put("address", "Lohoner, Nashik");
        b.put("registrationNo", "REG-001");
        b.put("logoFileId", logo);
        b.put("stampFileId", stamp);
        b.put("signatureFileId", sign);
        return b;
    }

    private static Map<String, Object> officeBody(String start, String end, List<String> weeklyOff) {
        Map<String, Object> b = new HashMap<>();
        b.put("officeLat", 20.4375);
        b.put("officeLng", 74.0833);
        b.put("radiusM", 100);
        b.put("officeStart", start);
        b.put("officeEnd", end);
        b.put("graceMin", 10);
        b.put("weeklyOff", weeklyOff);
        b.put("alertLeadDays", 2);
        b.put("morningAlertTime", "09:00");
        return b;
    }

    private UUID upload(byte[] content, String name) throws Exception {
        String res = mvc.perform(multipart("/api/v1/files")
                        .file(new MockMultipartFile("file", name, "application/octet-stream", content))
                        .with(bearer(owner)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(json.readTree(res).get("id").asString());
    }

    private ResultActions send(MockHttpServletRequestBuilder req, String token, Object body) throws Exception {
        return mvc.perform(req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body))
                .with(bearer(token)));
    }

    private String createUser(String role) throws Exception {
        int n = SEQ.incrementAndGet();
        String mobile = "96" + String.format("%08d", n);
        String email = "settings" + n + "@test.local";
        String password = "password-" + n;
        send(post("/api/v1/users"), owner, Map.of("name", "Settings " + n, "mobile", mobile, "email", email,
                "role", role, "password", password)).andExpect(status().isCreated());
        return auth.login(mobile, password, email);
    }
}
