package in.bhairavi.app.investor;

import static in.bhairavi.app.support.AuthClient.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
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

/** Investors: INVR-01, 02, 03, 05, 06; data scope OWN / TEAM / ALL; audit; 403 without rights. */
class InvestorApiTest extends IntegrationTest {

    private static final AtomicInteger SEQ = new AtomicInteger(0);
    private static final byte[] PDF = "%PDF-1.7\n%%EOF".getBytes(StandardCharsets.US_ASCII);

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

    // ------------------------------------------------------------------------------------------ INVR-01 / 05

    @Test
    void createsInvestorWithCustomerNumberAndEncryptedPii() throws Exception {
        Map<String, Object> body = investorBody();
        JsonNode saved = created(owner, body);
        JsonNode inv = saved.get("investor");
        assertThat(inv.get("customerNo").asString()).matches("C\\d{4,}");
        assertThat(inv.get("aadhaar").asString()).isEqualTo("234523458020"); // owner holds PII:VIEW
        assertThat(inv.get("pan").asString()).isEqualTo("ABCDE1234F");
        assertThat(inv.get("piiVisible").asBoolean()).isTrue();
        assertThat(inv.get("nominees").get(0).get("sharePercent").asInt()).isEqualTo(100);

        Map<String, Object> row = jdbc.queryForMap("select aadhaar_enc, pan_enc, bank_account_enc, pan_hash, "
                + "mobile_hash, nominee_json::text as nominees from investor where id = ?::uuid", id(inv));
        assertThat((String) row.get("aadhaar_enc")).startsWith("v1:").doesNotContain("8020");
        assertThat((String) row.get("pan_enc")).startsWith("v1:").doesNotContain("ABCDE");
        assertThat((String) row.get("bank_account_enc")).startsWith("v1:");
        assertThat((String) row.get("pan_hash")).hasSize(64);
        assertThat((String) row.get("nominees")).contains("Sunita");
    }

    @Test
    void customerNumbersAreSequential() throws Exception {
        int a = Integer.parseInt(created(owner, investorBody()).get("investor").get("customerNo").asString().substring(1));
        int b = Integer.parseInt(created(owner, investorBody()).get("investor").get("customerNo").asString().substring(1));
        assertThat(b).isEqualTo(a + 1);
    }

    @Test
    void userWithoutPiiViewSeesMaskedValues() throws Exception {
        TestUser emp = employeeWithInvestorRights();
        JsonNode inv = created(emp.token, investorBody()).get("investor");
        assertThat(inv.get("aadhaar").asString()).isEqualTo("XXXX XXXX 8020");
        assertThat(inv.get("pan").asString()).isEqualTo("XXXXXX234F");
        assertThat(inv.get("bankAccount").asString()).isEqualTo("XXXXXXX6789");
        assertThat(inv.get("piiVisible").asBoolean()).isFalse();

        getJson("/api/v1/investors?q=" + inv.get("customerNo").asString(), owner)
                .get("content").forEach(r -> assertThat(r.get("pan").asString()).isEqualTo("XXXXXX234F"));
    }

    @Test
    void auditLogMasksPiiAndRecordsSensitiveViews() throws Exception {
        String id = id(created(owner, investorBody()).get("investor"));
        Map<String, Object> createRow = jdbc.queryForMap("select after_json->>'aadhaar' as aadhaar, "
                + "after_json->>'pan' as pan, after_json::text as full from audit_log "
                + "where entity_type = 'INVESTOR' and action = 'CREATE' and entity_id = ?::uuid", id);
        assertThat(createRow.get("aadhaar")).isEqualTo("XXXX XXXX 8020");
        assertThat(createRow.get("pan")).isEqualTo("XXXXXX234F");
        assertThat((String) createRow.get("full")).doesNotContain("234523458020", "ABCDE1234F", "123456789");

        getJson("/api/v1/investors/" + id, owner);
        Long views = jdbc.queryForObject("select count(*) from audit_log where entity_type = 'INVESTOR' "
                + "and action = 'VIEW_SENSITIVE' and entity_id = ?::uuid", Long.class, id);
        assertThat(views).isEqualTo(1);
    }

    @Test
    void updateKeepsOmittedPiiAndClearsEmptyPii() throws Exception {
        String id = id(created(owner, investorBody()).get("investor"));
        Map<String, Object> change = investorBody();
        change.put("nameEn", "Ramesh Patil");
        change.remove("aadhaar");
        change.put("pan", "");
        send(patch("/api/v1/investors/" + id), owner, change)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.investor.nameEn").value("Ramesh Patil"))
                .andExpect(jsonPath("$.investor.aadhaar").value("234523458020"))
                .andExpect(jsonPath("$.investor.pan").doesNotExist());
        Long updates = jdbc.queryForObject("select count(*) from audit_log where entity_type = 'INVESTOR' "
                + "and action = 'UPDATE' and entity_id = ?::uuid and before_json->>'nameEn' <> after_json->>'nameEn'",
                Long.class, id);
        assertThat(updates).isEqualTo(1);
    }

    @Test
    void fieldsAreValidated() throws Exception {
        expectError(with("nameMr", "Surekha Jagtap"), "NAME_MR_INVALID");
        expectError(with("nameMr", "सुरेखा Jagtap"), "NAME_MR_INVALID");
        expectError(with("pan", "ABC123"), "PAN_INVALID");
        expectError(with("aadhaar", "1234"), "AADHAAR_INVALID");
        expectError(with("ifsc", "SBIN1234567"), "IFSC_INVALID");
        expectError(with("ifsc", ""), "BANK_DETAILS_INCOMPLETE");
        expectError(with("mobile", "12345"), "INVESTOR_MOBILE_INVALID");
        expectError(with("upiId", "no-at-sign"), "UPI_INVALID");
        expectError(with("nominees", List.of(nominee("A", 60))), "NOMINEE_INVALID");
        expectError(with("nominees", List.of(nominee("A", 60), nominee("B", 50))), "NOMINEE_INVALID");
        send(post("/api/v1/investors"), owner, with("nameEn", " "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    // ------------------------------------------------------------------------------------------ INVR-02

    @Test
    void warnsAboutDuplicatesByMobileOrPanButStillSaves() throws Exception {
        String pan = uniquePan();
        Map<String, Object> first = investorBody();
        first.put("pan", pan);
        JsonNode a = created(owner, first).get("investor");

        Map<String, Object> sameMobile = investorBody();
        sameMobile.put("mobile", "+91 " + a.get("mobile").asString());
        sameMobile.put("pan", uniquePan());
        JsonNode second = created(owner, sameMobile);
        assertThat(second.get("duplicates")).hasSize(1);
        assertThat(second.get("duplicates").get(0).get("customerNo").asString())
                .isEqualTo(a.get("customerNo").asString());
        assertThat(second.get("duplicates").get(0).get("matchedOn").get(0).asString()).isEqualTo("MOBILE");

        JsonNode byPan = getJson("/api/v1/investors/duplicates?pan=" + pan.toLowerCase(), owner);
        assertThat(byPan).hasSize(1);
        assertThat(byPan.get(0).get("matchedOn").get(0).asString()).isEqualTo("PAN");

        JsonNode excluded = getJson("/api/v1/investors/duplicates?pan=" + pan + "&excludeId=" + id(a), owner);
        assertThat(excluded).isEmpty();

        mvc.perform(get("/api/v1/investors/duplicates").with(bearer(owner)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("DUPLICATE_QUERY_EMPTY"));
    }

    @Test
    void duplicateCheckSeesInvestorsOutsideTheCallersScope() throws Exception {
        TestUser emp = employeeWithInvestorRights();
        Map<String, Object> body = investorBody();
        body.put("pan", uniquePan());
        JsonNode ownerInvestor = created(owner, body).get("investor");
        JsonNode dupes = getJson("/api/v1/investors/duplicates?mobile=" + ownerInvestor.get("mobile").asString(),
                emp.token);
        assertThat(dupes).hasSize(1);
    }

    // ------------------------------------------------------------------------------------------ data scope

    @Test
    void ownScopeSeesOnlyInvestorsTheyCreated() throws Exception {
        TestUser a = employeeWithInvestorRights();
        TestUser b = employeeWithInvestorRights();
        String mine = id(created(a.token, investorBody()).get("investor"));
        String theirs = id(created(b.token, investorBody()).get("investor"));

        List<String> seen = ids(getJson("/api/v1/investors?size=100", a.token).get("content"));
        assertThat(seen).contains(mine).doesNotContain(theirs);
        mvc.perform(get("/api/v1/investors/" + theirs).with(bearer(a.token)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("INVESTOR_NOT_FOUND"));
        send(patch("/api/v1/investors/" + theirs), a.token, investorBody()).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/investors/" + theirs + "/documents").with(bearer(a.token)))
                .andExpect(status().isNotFound());

        assertThat(ids(getJson("/api/v1/investors?size=500", owner).get("content"))).contains(mine, theirs);
    }

    @Test
    void teamScopeSeesTheTeamsInvestors() throws Exception {
        TestUser manager = createUser("MANAGER", null);
        TestUser member = employeeWithInvestorRights(manager.id);
        TestUser outsider = employeeWithInvestorRights();
        String teamInvestor = id(created(member.token, investorBody()).get("investor"));
        String otherInvestor = id(created(outsider.token, investorBody()).get("investor"));
        String managersOwn = id(created(manager.token, investorBody()).get("investor"));

        List<String> seen = ids(getJson("/api/v1/investors?size=100", manager.token).get("content"));
        assertThat(seen).contains(teamInvestor, managersOwn).doesNotContain(otherInvestor);
        mvc.perform(get("/api/v1/investors/" + teamInvestor).with(bearer(manager.token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.aadhaar").value("XXXX XXXX 8020")); // managers do not hold PII:VIEW
    }

    // ------------------------------------------------------------------------------------------ INVR-03

    @Test
    void documentsAreTaggedAndVersioned() throws Exception {
        String id = id(created(owner, investorBody()).get("investor"));
        upload(id, "PAN", owner).andExpect(status().isCreated()).andExpect(jsonPath("$.docVersion").value(1));
        upload(id, "pan", owner).andExpect(status().isCreated()).andExpect(jsonPath("$.docVersion").value(2));
        upload(id, "PHOTO", owner).andExpect(status().isCreated()).andExpect(jsonPath("$.docVersion").value(1));
        upload(id, "SELFIE", owner).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVESTOR_DOC_TYPE_INVALID"));

        JsonNode docs = getJson("/api/v1/investors/" + id + "/documents", owner);
        assertThat(docs).hasSize(3);
        assertThat(docs.get(0).get("entityType").asString()).isEqualTo("INVESTOR");
    }

    @Test
    void documentsCanBeDeletedSoftlyAndTheOlderVersionStays() throws Exception {
        String id = id(created(owner, investorBody()).get("investor"));
        upload(id, "PAN", owner).andExpect(status().isCreated());
        String v2 = json.readTree(upload(id, "PAN", owner).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("id").asString();

        mvc.perform(delete("/api/v1/investors/" + id + "/documents/" + v2).with(bearer(owner)))
                .andExpect(status().isNoContent());
        JsonNode docs = getJson("/api/v1/investors/" + id + "/documents", owner);
        assertThat(docs).hasSize(1);
        assertThat(docs.get(0).get("docVersion").asInt()).isEqualTo(1);

        // Kept in the database and audited as DELETE; a deleted file cannot be opened or deleted again.
        assertThat(jdbc.queryForObject("select deleted_at is not null from stored_file where id = ?::uuid",
                Boolean.class, v2)).isTrue();
        assertThat(jdbc.queryForObject("select count(*) from audit_log where entity_type = 'FILE' and action = 'DELETE' "
                + "and entity_id = ?::uuid", Long.class, v2)).isEqualTo(1);
        mvc.perform(get("/api/v1/files/" + v2 + "/url").with(bearer(owner))).andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/investors/" + id + "/documents/" + v2).with(bearer(owner)))
                .andExpect(status().isNotFound());

        // The next upload continues the numbering (v3), so versions are never reused.
        upload(id, "PAN", owner).andExpect(jsonPath("$.docVersion").value(3));
    }

    @Test
    void aDocumentCanOnlyBeDeletedThroughItsOwnInvestorAndScope() throws Exception {
        TestUser a = employeeWithInvestorRights();
        String ownerInvestor = id(created(owner, investorBody()).get("investor"));
        String file = json.readTree(upload(ownerInvestor, "PHOTO", owner).andReturn().getResponse()
                .getContentAsString()).get("id").asString();
        String other = id(created(owner, investorBody()).get("investor"));

        mvc.perform(delete("/api/v1/investors/" + other + "/documents/" + file).with(bearer(owner)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("FILE_NOT_FOUND"));
        mvc.perform(delete("/api/v1/investors/" + ownerInvestor + "/documents/" + file).with(bearer(a.token)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("INVESTOR_NOT_FOUND"));
        assertThat(getJson("/api/v1/investors/" + ownerInvestor + "/documents", owner)).hasSize(1);
    }

    @Test
    void investorDocumentsOpenOnlyForUsersWhoMaySeeTheInvestor() throws Exception {
        TestUser a = employeeWithInvestorRights();
        TestUser b = employeeWithInvestorRights();
        String id = id(created(a.token, investorBody()).get("investor"));
        String file = json.readTree(upload(id, "PAN", a.token).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("id").asString();

        mvc.perform(get("/api/v1/files/" + file + "/url").with(bearer(a.token))).andExpect(status().isOk());
        mvc.perform(get("/api/v1/files/" + file + "/url").with(bearer(owner))).andExpect(status().isOk());
        mvc.perform(get("/api/v1/files/" + file + "/url").with(bearer(b.token)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("FILE_NOT_FOUND"));
    }

    // ------------------------------------------------------------------------------------------ 403

    @Test
    void everyEndpointNeedsItsPermission() throws Exception {
        TestUser plain = createUser("EMPLOYEE", null); // employees start without investor rights
        String someId = id(created(owner, investorBody()).get("investor"));
        List<AbstractMockHttpServletRequestBuilder<?>> calls = List.of(
                get("/api/v1/investors"),
                post("/api/v1/investors").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(investorBody())),
                get("/api/v1/investors/duplicates?mobile=9876543210"),
                get("/api/v1/investors/" + someId),
                patch("/api/v1/investors/" + someId).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(investorBody())),
                get("/api/v1/investors/" + someId + "/documents"),
                delete("/api/v1/investors/" + someId + "/documents/" + UUID.randomUUID()),
                multipart("/api/v1/investors/" + someId + "/documents")
                        .file(new MockMultipartFile("file", "a.pdf", "application/pdf", PDF)).param("docType", "PAN"));
        for (AbstractMockHttpServletRequestBuilder<?> call : calls) {
            mvc.perform(call.with(bearer(plain.token)))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        }
    }

    // ------------------------------------------------------------------------------------------ helpers

    record TestUser(UUID id, String token) {
    }

    private TestUser employeeWithInvestorRights() throws Exception {
        return employeeWithInvestorRights(null);
    }

    private TestUser employeeWithInvestorRights(UUID reportsTo) throws Exception {
        Map<String, Object> body = userBody("EMPLOYEE", reportsTo);
        UUID id = createUserRow(body);
        send(put("/api/v1/users/{id}/permissions", id), owner, Map.of("permissions", List.of(
                Map.of("code", "INVESTOR:VIEW", "scope", "OWN"),
                Map.of("code", "INVESTOR:EDIT", "scope", "OWN"),
                Map.of("code", "INVESTOR:CREATE"),
                Map.of("code", "FILE:UPLOAD"),
                Map.of("code", "FILE:VIEW"))))
                .andExpect(status().isOk());
        return new TestUser(id, login(body));
    }

    private TestUser createUser(String role, UUID reportsTo) throws Exception {
        Map<String, Object> body = userBody(role, reportsTo);
        UUID id = createUserRow(body);
        return new TestUser(id, login(body));
    }

    private UUID createUserRow(Map<String, Object> body) throws Exception {
        JsonNode created = json.readTree(send(post("/api/v1/users"), owner, body)
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        return UUID.fromString(created.get("id").asString());
    }

    private String login(Map<String, Object> body) throws Exception {
        return auth.login((String) body.get("mobile"), (String) body.get("password"), (String) body.get("email"));
    }

    private static Map<String, Object> userBody(String role, UUID reportsTo) {
        int n = SEQ.incrementAndGet();
        Map<String, Object> body = new HashMap<>();
        body.put("name", "Investor Staff " + n);
        body.put("mobile", "96" + String.format("%08d", n));
        body.put("email", "inv-staff" + n + "@test.local");
        body.put("role", role);
        body.put("password", "password-" + n);
        if (reportsTo != null) {
            body.put("reportsTo", reportsTo.toString());
        }
        return body;
    }

    private static Map<String, Object> investorBody() {
        int n = SEQ.incrementAndGet();
        Map<String, Object> body = new HashMap<>();
        body.put("nameEn", "Ramesh Patil " + n);
        body.put("nameMr", "रमेश पाटील");
        body.put("mobile", "88" + String.format("%08d", n));
        body.put("email", "investor" + n + "@example.com");
        body.put("address", "Lohoner, Nashik");
        body.put("dob", "1970-05-14");
        body.put("anniversary", "1995-02-20");
        body.put("aadhaar", "2345 2345 8020");
        body.put("pan", "abcde1234f");
        body.put("bankAccount", "00123456789");
        body.put("ifsc", "sbin0001234");
        body.put("upiId", "ramesh@okaxis");
        body.put("nominees", List.of(Map.of("name", "Sunita Patil", "relation", "Wife", "mobile", "9876500001",
                "sharePercent", 100)));
        return body;
    }

    private static Map<String, Object> nominee(String name, int share) {
        return Map.of("name", name, "relation", "Son", "sharePercent", share);
    }

    private static Map<String, Object> with(String key, Object value) {
        Map<String, Object> b = investorBody();
        b.put(key, value);
        return b;
    }

    private static String uniquePan() {
        int n = SEQ.incrementAndGet();
        return "PQRST" + String.format("%04d", n % 10000) + "Z";
    }

    private void expectError(Map<String, Object> body, String code) throws Exception {
        send(post("/api/v1/investors"), owner, body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(code));
    }

    private JsonNode created(String token, Map<String, Object> body) throws Exception {
        return json.readTree(send(post("/api/v1/investors"), token, body)
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
    }

    private ResultActions upload(String id, String docType, String token) throws Exception {
        return mvc.perform(multipart("/api/v1/investors/" + id + "/documents")
                .file(new MockMultipartFile("file", "doc.pdf", "application/pdf", PDF))
                .param("docType", docType).with(bearer(token)));
    }

    private ResultActions send(MockHttpServletRequestBuilder req, String token, Object body) throws Exception {
        return mvc.perform(req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body))
                .with(bearer(token)));
    }

    private JsonNode getJson(String path, String token) throws Exception {
        return json.readTree(mvc.perform(get(path).with(bearer(token)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    private static String id(JsonNode investor) {
        return investor.get("id").asString();
    }

    private static List<String> ids(JsonNode rows) {
        List<String> out = new ArrayList<>();
        rows.forEach(r -> out.add(r.get("id").asString()));
        return out;
    }
}
