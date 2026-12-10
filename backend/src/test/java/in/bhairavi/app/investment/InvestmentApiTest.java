package in.bhairavi.app.investment;

import static in.bhairavi.app.support.AuthClient.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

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

/**
 * Investments: INVT-01..04, 08 (R1 part) and the owner's approval rule. Staff draft → submit → Admin approves
 * (Ref. No. taken) or rejects with a reason; Admin / Super Admin activate their own drafts directly.
 */
class InvestmentApiTest extends IntegrationTest {

    private static final AtomicInteger SEQ = new AtomicInteger(0);
    private static final long LAKH = 100_000L * 100;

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

    // ------------------------------------------------------------------------------------------ preview

    @Test
    void previewMatchesTheSampleNote() throws Exception {
        JsonNode p = postOk("/api/v1/investments/preview", owner, sampleTerms());
        assertThat(p.get("payoutPerPeriod").asLong()).isEqualTo(2_000_000L);
        assertThat(p.get("firstPayoutDate").asString()).isEqualTo("2025-09-06");
        assertThat(p.get("schedule")).hasSize(12);
        assertThat(p.get("amountInWords").get("mr").asString()).isEqualTo("दहा लाख रुपये मात्र");
        assertThat(p.get("amountInWords").get("en").asString()).isEqualTo("Ten Lakh Rupees Only");
        assertThat(p.get("payoutInWords").get("mr").asString()).isEqualTo("वीस हजार रुपये मात्र");
    }

    @Test
    void previewExplainsWhatIsMissing() throws Exception {
        Map<String, Object> t = sampleTerms();
        t.remove("rateBp");
        send(post("/api/v1/investments/preview"), owner, t)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVESTMENT_TERMS_INVALID"))
                .andExpect(jsonPath("$.detail").value("Enter the rate of return."));
    }

    // ------------------------------------------------------------------------------------------ approval flow

    @Test
    void staffDraftIsApprovedByAdminAndGetsTheRefNo() throws Exception {
        TestUser emp = staff("EMPLOYEE", null);
        TestUser admin = staff("ADMIN", null);
        String investor = investor(emp.token);

        JsonNode draft = created(emp.token, investmentBody(investor, sampleTerms()));
        String id = draft.get("id").asString();
        assertThat(draft.get("status").asString()).isEqualTo("DRAFT");
        assertThat(draft.get("refNo").isNull()).isTrue();
        assertThat(draft.get("payoutAmount").asLong()).isEqualTo(2_000_000L);
        assertThat(draft.get("payoutDay").asInt()).isEqualTo(6);

        // Staff cannot activate; they submit.
        mvc.perform(post("/api/v1/investments/" + id + "/activate").with(bearer(emp.token)))
                .andExpect(status().isForbidden());
        postOk("/api/v1/investments/" + id + "/submit", emp.token, Map.of());
        send(patch("/api/v1/investments/" + id), emp.token, updateBody(sampleTerms(), null))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVESTMENT_STATUS_NOT_ALLOWED"));

        // Admin rejects (reason required) → back to draft; staff fixes and resubmits; Admin approves.
        send(post("/api/v1/investments/" + id + "/reject"), admin.token, Map.of("reason", " "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("REASON_REQUIRED"));
        JsonNode rejected = postOk("/api/v1/investments/" + id + "/reject", admin.token,
                Map.of("reason", "Rate should be 1.5 %"));
        assertThat(rejected.get("status").asString()).isEqualTo("DRAFT");
        assertThat(rejected.get("rejectionReason").asString()).isEqualTo("Rate should be 1.5 %");

        Map<String, Object> fixed = sampleTerms();
        fixed.put("rateBp", 150);
        String cheque = draft.get("securityCheque").get("id").asString();
        JsonNode edited = json.readTree(send(patch("/api/v1/investments/" + id), emp.token, updateBody(fixed, cheque))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(edited.get("payoutAmount").asLong()).isEqualTo(1_500_000L);
        postOk("/api/v1/investments/" + id + "/submit", emp.token, Map.of());

        JsonNode active = postOk("/api/v1/investments/" + id + "/activate", admin.token, Map.of());
        assertThat(active.get("status").asString()).isEqualTo("ACTIVE");
        assertThat(active.get("refNo").asString()).matches("MOIN\\d{3,}/" + thisYear());
        assertThat(active.get("decidedBy").asString()).isEqualTo(admin.id.toString());

        assertThat(auditCount(id, "REJECT")).isEqualTo(1);
        assertThat(auditCount(id, "APPROVE")).isEqualTo(1);
        mvc.perform(post("/api/v1/investments/" + id + "/activate").with(bearer(admin.token)))
                .andExpect(status().isConflict());
    }

    @Test
    void adminApprovesAManagersInvestment() throws Exception {
        TestUser manager = staff("MANAGER", null);
        TestUser admin = staff("ADMIN", null);
        String investor = investor(manager.token);
        String id = created(manager.token, investmentBody(investor, sampleTerms())).get("id").asString();
        postOk("/api/v1/investments/" + id + "/submit", manager.token, Map.of());
        assertThat(postOk("/api/v1/investments/" + id + "/activate", admin.token, Map.of()).get("status").asString())
                .isEqualTo("ACTIVE");
    }

    @Test
    void ownerActivatesOwnDraftDirectlyAndFixedTermGetsFtin() throws Exception {
        String investor = investor(owner);
        Map<String, Object> fixed = new HashMap<>(Map.of("type", "FIXED", "amount", 5 * LAKH, "investDate", "2025-10-06",
                "tenureType", "FIXED_MONTHS", "tenureMonths", 42, "maturityAmount", 10 * LAKH));
        JsonNode draft = created(owner, investmentBody(investor, fixed));
        assertThat(draft.get("maturityDate").asString()).isEqualTo("2029-04-06");
        assertThat(draft.get("calculation").get("maturityInWords").get("mr").asString()).isEqualTo("दहा लाख रुपये मात्र");

        JsonNode active = postOk("/api/v1/investments/" + draft.get("id").asString() + "/activate", owner, Map.of());
        assertThat(active.get("refNo").asString()).matches("FTIN\\d{3,}/" + thisYear());
        assertThat(active.get("submittedAt").isNull()).isTrue();
    }

    @Test
    void parallelActivationsGetDistinctRefNos() throws Exception {
        String investor = investor(owner);
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            ids.add(created(owner, investmentBody(investor, sampleTerms())).get("id").asString());
        }
        Set<String> refs = new HashSet<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(8)) {
            List<Future<String>> futures = new ArrayList<>();
            for (String id : ids) {
                futures.add(pool.submit(() -> postOk("/api/v1/investments/" + id + "/activate", owner, Map.of())
                        .get("refNo").asString()));
            }
            for (Future<String> f : futures) {
                refs.add(f.get());
            }
        }
        assertThat(refs).hasSize(8);
        List<Integer> numbers = refs.stream().map(r -> Integer.parseInt(r.substring(4, r.indexOf('/')))).sorted().toList();
        assertThat(numbers.get(7) - numbers.get(0)).isEqualTo(7); // consecutive: no gaps
    }

    @Test
    void securityChequeIsNeededBeforeApprovalButNotForADraft() throws Exception {
        TestUser emp = staff("EMPLOYEE", null);
        String investor = investor(emp.token);
        Map<String, Object> noCheque = Map.of("investorId", investor, "terms", sampleTerms(), "mode", "NEFT");
        String id = created(emp.token, noCheque).get("id").asString(); // a draft may be saved without it

        send(post("/api/v1/investments/" + id + "/submit"), emp.token, Map.of())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("SECURITY_CHEQUE_REQUIRED"));
        send(post("/api/v1/investments/" + id + "/activate"), owner, Map.of())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("SECURITY_CHEQUE_REQUIRED"));

        send(patch("/api/v1/investments/" + id), emp.token, updateBody(sampleTerms(), cheque())).andExpect(status().isOk());
        assertThat(postOk("/api/v1/investments/" + id + "/submit", emp.token, Map.of()).get("status").asString())
                .isEqualTo("PENDING_APPROVAL");
    }

    // ------------------------------------------------------------------------------------------ INVT-03

    @Test
    void activeInvestmentChangesOnlyThroughTheLoggedAdminOverride() throws Exception {
        TestUser emp = staff("EMPLOYEE", null);
        String investor = investor(owner);
        String id = created(owner, investmentBody(investor, sampleTerms())).get("id").asString();
        postOk("/api/v1/investments/" + id + "/activate", owner, Map.of());

        send(patch("/api/v1/investments/" + id), owner, updateBody(sampleTerms(), null))
                .andExpect(status().isConflict());
        send(patch("/api/v1/investments/" + id + "/payout-amount"), owner, Map.of("amount", 2_100_000L))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("REASON_REQUIRED"));
        send(patch("/api/v1/investments/" + id + "/payout-amount"), emp.token,
                Map.of("amount", 2_100_000L, "reason", "x")).andExpect(status().isForbidden());

        JsonNode changed = json.readTree(send(patch("/api/v1/investments/" + id + "/payout-amount"), owner,
                Map.of("amount", 2_100_000L, "reason", "Agreed ₹21,000 with investor"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(changed.get("payoutAmount").asLong()).isEqualTo(2_100_000L);
        assertThat(changed.get("payoutAmountCalculated").asLong()).isEqualTo(2_000_000L);
        assertThat(changed.get("calculation").get("schedule").get(0).get("amount").asLong()).isEqualTo(2_100_000L);

        Map<String, Object> log = jdbc.queryForMap("select before_json->>'payoutAmount' as before, "
                + "after_json->>'payoutAmount' as after, after_json->>'overrideReason' as reason from audit_log "
                + "where entity_type = 'INVESTMENT' and entity_id = ?::uuid and action = 'UPDATE' "
                + "and after_json->>'payoutAmount' = '2100000'", id);
        assertThat(log).containsEntry("before", "2000000").containsEntry("reason", "Agreed ₹21,000 with investor");
    }

    // ------------------------------------------------------------------------------------------ scope

    @Test
    void ownScopeSeesOnlyOwnInvestmentsAndOnlyVisibleInvestors() throws Exception {
        TestUser a = staff("EMPLOYEE", null);
        TestUser b = staff("EMPLOYEE", null);
        String investorA = investor(a.token);
        String mine = created(a.token, investmentBody(investorA, sampleTerms())).get("id").asString();

        mvc.perform(get("/api/v1/investments/" + mine).with(bearer(b.token)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("INVESTMENT_NOT_FOUND"));
        JsonNode bList = getJson("/api/v1/investments?size=100", b.token);
        bList.get("content").forEach(r -> assertThat(r.get("id").asString()).isNotEqualTo(mine));
        // B cannot open A's investor, so cannot invest for it either.
        send(post("/api/v1/investments"), b.token, investmentBody(investorA, sampleTerms()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("INVESTOR_NOT_FOUND"));

        JsonNode byInvestor = getJson("/api/v1/investments?investorId=" + investorA, owner);
        assertThat(byInvestor.get("content")).hasSize(1);
        assertThat(byInvestor.get("content").get(0).get("investor").get("customerNo").asString()).startsWith("C");
    }

    // ------------------------------------------------------------------------------------------ 403

    @Test
    void everyEndpointNeedsItsPermission() throws Exception {
        TestUser plain = createUser("EMPLOYEE", null); // no investment rights by default
        String investor = investor(owner);
        String id = created(owner, investmentBody(investor, sampleTerms())).get("id").asString();
        List<MockHttpServletRequestBuilder> calls = List.of(
                json(post("/api/v1/investments/preview"), sampleTerms()),
                get("/api/v1/investments"),
                json(post("/api/v1/investments"), investmentBody(investor, sampleTerms())),
                get("/api/v1/investments/" + id),
                json(patch("/api/v1/investments/" + id), updateBody(sampleTerms(), null)),
                post("/api/v1/investments/" + id + "/submit"),
                post("/api/v1/investments/" + id + "/activate"),
                json(post("/api/v1/investments/" + id + "/reject"), Map.of("reason", "x")),
                json(patch("/api/v1/investments/" + id + "/payout-amount"), Map.of("amount", 1, "reason", "x")));
        for (MockHttpServletRequestBuilder call : calls) {
            mvc.perform(call.with(bearer(plain.token))).andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        }
    }

    // ------------------------------------------------------------------------------------------ helpers

    record TestUser(UUID id, String token) {
    }

    /** A user with the investment rights their role allows (employees get investor + investment create/view/edit). */
    private TestUser staff(String role, UUID reportsTo) throws Exception {
        Map<String, Object> body = userBody(role, reportsTo);
        UUID id = createUserRow(body);
        if (role.equals("EMPLOYEE")) {
            send(put("/api/v1/users/{id}/permissions", id), owner, Map.of("permissions", List.of(
                    Map.of("code", "INVESTOR:VIEW", "scope", "OWN"), Map.of("code", "INVESTOR:CREATE"),
                    Map.of("code", "INVESTMENT:VIEW", "scope", "OWN"), Map.of("code", "INVESTMENT:EDIT", "scope", "OWN"),
                    Map.of("code", "INVESTMENT:CREATE")))).andExpect(status().isOk());
        }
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
        body.put("name", "Investment Staff " + n);
        body.put("mobile", "95" + String.format("%08d", n));
        body.put("email", "invt-staff" + n + "@test.local");
        body.put("role", role);
        body.put("password", "password-" + n);
        if (reportsTo != null) {
            body.put("reportsTo", reportsTo.toString());
        }
        return body;
    }

    private String investor(String token) throws Exception {
        int n = SEQ.incrementAndGet();
        JsonNode saved = json.readTree(send(post("/api/v1/investors"), token,
                Map.of("nameEn", "Investor " + n, "mobile", "87" + String.format("%08d", n)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        return saved.get("investor").get("id").asString();
    }

    /** ₹10,00,000 at 2 % per month, monthly, payout day 6, opened 27/08/2025 (PRD section 6). */
    private static Map<String, Object> sampleTerms() {
        Map<String, Object> t = new HashMap<>();
        t.put("type", "MONTHLY");
        t.put("amount", 10 * LAKH);
        t.put("rateBp", 200);
        t.put("rateBasis", "PER_MONTH");
        t.put("frequency", "MONTHLY");
        t.put("payoutDay", 6);
        t.put("investDate", "2025-08-27");
        t.put("tenureType", "OPEN");
        t.put("noticeDays", 30);
        return t;
    }

    /** Investment with a fresh unused security cheque (compulsory for approval, owner 8 Dec 2026). */
    private Map<String, Object> investmentBody(String investorId, Map<String, Object> terms) throws Exception {
        return Map.of("investorId", investorId, "terms", terms, "mode", "NEFT", "payoutMode", "UPI",
                "securityChequeId", cheque());
    }

    private static Map<String, Object> updateBody(Map<String, Object> terms, String chequeId) {
        Map<String, Object> b = new HashMap<>(Map.of("terms", terms, "mode", "NEFT", "payoutMode", "UPI"));
        if (chequeId != null) {
            b.put("securityChequeId", chequeId);
        }
        return b;
    }

    private String bankAccount;

    /** One unused cheque leaf in a one-leaf book of a test bank account. */
    private String cheque() throws Exception {
        if (bankAccount == null) {
            bankAccount = json.readTree(send(post("/api/v1/bank-accounts"), owner, Map.of("bank", "Test Bank",
                    "accountNo", "4" + String.format("%010d", SEQ.incrementAndGet() + 7_000_000L), "ifsc", "SBIN0001234"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asString();
        }
        String no = String.valueOf(500_000 + SEQ.incrementAndGet());
        String book = json.readTree(send(post("/api/v1/cheque-books"), owner, Map.of("bankAccountId", bankAccount,
                "firstNo", no, "lastNo", no)).andExpect(status().isCreated()).andReturn().getResponse()
                .getContentAsString()).get("id").asString();
        return getJson("/api/v1/cheque-leaves?bookId=" + book, owner).get("content").get(0).get("id").asString();
    }

    private JsonNode created(String token, Object body) throws Exception {
        return json.readTree(send(post("/api/v1/investments"), token, body)
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
    }

    private JsonNode postOk(String path, String token, Object body) throws Exception {
        return json.readTree(send(post(path), token, body)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder req, Object body) throws Exception {
        return req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
    }

    private ResultActions send(MockHttpServletRequestBuilder req, String token, Object body) throws Exception {
        return mvc.perform(json(req, body).with(bearer(token)));
    }

    private JsonNode getJson(String path, String token) throws Exception {
        return json.readTree(mvc.perform(get(path).with(bearer(token)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    private long auditCount(String id, String action) {
        return jdbc.queryForObject("select count(*) from audit_log where entity_type = 'INVESTMENT' and entity_id = ?::uuid "
                + "and action = ?", Long.class, id, action);
    }

    private static int thisYear() {
        return LocalDate.now(BusinessTime.IST).getYear();
    }
}
