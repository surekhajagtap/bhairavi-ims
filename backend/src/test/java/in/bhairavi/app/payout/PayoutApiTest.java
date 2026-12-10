package in.bhairavi.app.payout;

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
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import in.bhairavi.app.investment.application.InvestmentService;
import in.bhairavi.app.payout.application.PayoutService;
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

/** Payouts: PAY-01 (rows on activation), PAY-02 (mark paid), PAY-03 (lists), override and nightly jobs. */
class PayoutApiTest extends IntegrationTest {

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
    @Autowired
    PayoutService payoutService;
    @Autowired
    InvestmentService investmentService;

    AuthClient auth;
    String owner;
    String bankAccount;

    @BeforeEach
    void setUp() throws Exception {
        auth = new AuthClient(mvc, json, otp);
        owner = auth.loginOwner();
    }

    // ------------------------------------------------------------------------------------------ PAY-01

    @Test
    void activationCreatesTheScheduleOfTheSampleNote() throws Exception {
        String inv = activeInvestment(owner, investor(owner), monthly("2025-08-27"));
        JsonNode rows = list("?investmentId=" + inv + "&size=100", owner).get("content");
        LocalDate today = LocalDate.now(BusinessTime.IST);
        assertThat(rows.get(0).get("dueDate").asString()).isEqualTo("2025-09-06");
        assertThat(rows.get(0).get("amount").asLong()).isEqualTo(2_000_000L);
        assertThat(rows.get(0).get("kind").asString()).isEqualTo("RETURN");
        rows.forEach(r -> assertThat(LocalDate.parse(r.get("dueDate").asString()).getDayOfMonth()).isEqualTo(6));
        LocalDate last = LocalDate.parse(rows.get(rows.size() - 1).get("dueDate").asString());
        assertThat(last).isAfter(today.plusMonths(11)).isBeforeOrEqualTo(today.plusMonths(12)); // next 12 months kept
        assertThat(rows.get(0).get("refNo").asString()).startsWith("MOIN");
        assertThat(rows.get(0).get("investor").get("customerNo").asString()).startsWith("C");
    }

    @Test
    void fixedTermHasOneMaturityPayout() throws Exception {
        Map<String, Object> fixed = new HashMap<>(Map.of("type", "FIXED", "amount", 5 * LAKH, "investDate", "2025-10-06",
                "tenureType", "FIXED_MONTHS", "tenureMonths", 42, "maturityAmount", 10 * LAKH));
        String inv = activeInvestment(owner, investor(owner), fixed);
        JsonNode rows = list("?investmentId=" + inv, owner).get("content");
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).get("kind").asString()).isEqualTo("MATURITY");
        assertThat(rows.get(0).get("dueDate").asString()).isEqualTo("2029-04-06");
        assertThat(rows.get(0).get("amount").asLong()).isEqualTo(10 * LAKH);
    }

    @Test
    void draftsHaveNoPayouts() throws Exception {
        String investor = investor(owner);
        String draft = created(owner, investor, monthly("2025-08-27"));
        assertThat(list("?investmentId=" + draft, owner).get("totalElements").asLong()).isZero();
    }

    // ------------------------------------------------------------------------------------------ PAY-02, 03

    @Test
    void overdueListAndMarkPaid() throws Exception {
        String inv = activeInvestment(owner, investor(owner), monthly("2025-08-27"));
        JsonNode overdue = list("?due=OVERDUE&investmentId=" + inv + "&size=100", owner).get("content");
        assertThat(overdue.size()).isGreaterThan(10); // Sep 2025 … last month are unpaid
        JsonNode first = overdue.get(0);
        assertThat(first.get("status").asString()).isEqualTo("OVERDUE");
        assertThat(first.get("daysOverdue").asLong()).isPositive();
        String id = first.get("id").asString();

        paid(id, owner, Map.of("paidOn", "2025-09-06", "mode", "UPI")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PAID_REF_REQUIRED"));
        paid(id, owner, Map.of("paidOn", LocalDate.now(BusinessTime.IST).plusDays(1).toString(), "mode", "CASH"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("PAID_DATE_INVALID"));
        JsonNode done = json.readTree(paid(id, owner, Map.of("paidOn", "2025-09-06", "mode", "PHONEPE", "ref", "T2509061234"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(done.get("status").asString()).isEqualTo("PAID");
        assertThat(done.get("paidMode").asString()).isEqualTo("PHONEPE");
        paid(id, owner, Map.of("paidOn", "2025-09-06", "mode", "CASH")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PAYOUT_ALREADY_PAID"));

        assertThat(jdbc.queryForObject("select count(*) from audit_log where entity_type = 'PAYOUT' and action = 'UPDATE' "
                + "and entity_id = ?::uuid and after_json->>'status' = 'PAID'", Long.class, id)).isEqualTo(1);
        JsonNode after = list("?due=OVERDUE&investmentId=" + inv + "&size=100", owner).get("content");
        assertThat(after.size()).isEqualTo(overdue.size() - 1);
    }

    @Test
    void todayWeekAndMonthListRowsDueThen() throws Exception {
        LocalDate today = LocalDate.now(BusinessTime.IST);
        // Invested exactly one month ago with payout day = today's day: the first payout is due today.
        LocalDate invested = today.minusMonths(1);
        Map<String, Object> terms = monthly(invested.toString());
        terms.put("payoutDay", today.getDayOfMonth());
        terms.put("firstPayoutDate", today.toString());
        String inv = activeInvestment(owner, investor(owner), terms);
        for (String view : List.of("TODAY", "WEEK", "MONTH")) {
            JsonNode rows = list("?due=" + view + "&investmentId=" + inv, owner).get("content");
            assertThat(rows).as(view).hasSize(1);
            assertThat(rows.get(0).get("dueDate").asString()).isEqualTo(today.toString());
        }
    }

    // ------------------------------------------------------------------------------------------ override, jobs

    @Test
    void adminOverrideChangesOnlyUnpaidFutureRows() throws Exception {
        String inv = activeInvestment(owner, investor(owner), monthly("2025-08-27"));
        String firstId = list("?due=OVERDUE&investmentId=" + inv, owner).get("content").get(0).get("id").asString();
        paid(firstId, owner, Map.of("paidOn", "2025-09-06", "mode", "CASH")).andExpect(status().isOk());

        send(patch("/api/v1/investments/" + inv + "/payout-amount"), owner, Map.of("amount", 2_100_000L, "reason", "Agreed"))
                .andExpect(status().isOk());
        LocalDate today = LocalDate.now(BusinessTime.IST);
        for (JsonNode r : list("?investmentId=" + inv + "&size=100", owner).get("content")) {
            LocalDate due = LocalDate.parse(r.get("dueDate").asString());
            long expected = r.get("id").asString().equals(firstId) || due.isBefore(today) ? 2_000_000L : 2_100_000L;
            assertThat(r.get("amount").asLong()).as(due.toString()).isEqualTo(expected);
        }
    }

    @Test
    void nightlyJobsMarkOverdueAndExtendIdempotently() throws Exception {
        String inv = activeInvestment(owner, investor(owner), monthly("2025-08-27"));
        int marked = payoutService.markOverdue(LocalDate.now(BusinessTime.IST));
        assertThat(marked).isPositive();
        assertThat(jdbc.queryForObject("select count(*) from payout where investment_id = ?::uuid and status = 'OVERDUE'",
                Long.class, inv)).isPositive();
        investmentService.extendOpenSchedules();
        long before = jdbc.queryForObject("select count(*) from payout where investment_id = ?::uuid", Long.class, inv);
        assertThat(investmentService.extendOpenSchedules()).isZero();
        assertThat(jdbc.queryForObject("select count(*) from payout where investment_id = ?::uuid", Long.class, inv))
                .isEqualTo(before);
    }

    // ------------------------------------------------------------------------------------------ scope, 403

    @Test
    void ownScopeSeesOnlyPayoutsOfOwnInvestments() throws Exception {
        TestUser a = staff();
        TestUser b = staff();
        String mine = activeInvestment(a.token, investor(a.token), monthly("2025-08-27"));
        String theirs = activeInvestment(b.token, investor(b.token), monthly("2025-08-27"));
        List<String> seen = new ArrayList<>();
        list("?size=200", a.token).get("content").forEach(r -> seen.add(r.get("investmentId").asString()));
        assertThat(seen).contains(mine).doesNotContain(theirs);
        String theirRow = list("?investmentId=" + theirs, owner).get("content").get(0).get("id").asString();
        paid(theirRow, a.token, Map.of("paidOn", "2025-09-06", "mode", "CASH")).andExpect(status().isNotFound());
    }

    @Test
    void everyEndpointNeedsItsPermission() throws Exception {
        String inv = activeInvestment(owner, investor(owner), monthly("2025-08-27"));
        String row = list("?investmentId=" + inv, owner).get("content").get(0).get("id").asString();
        TestUser plain = staff();
        send(put("/api/v1/users/{id}/permissions", plain.id), owner, Map.of("permissions", List.of())).andExpect(status().isOk());
        String noRights = login(plain.body);
        mvc.perform(get("/api/v1/payouts").with(bearer(noRights))).andExpect(status().isForbidden());
        paid(row, noRights, Map.of("paidOn", "2025-09-06", "mode", "CASH")).andExpect(status().isForbidden());
        // Seeing payouts is not enough to mark them paid.
        send(put("/api/v1/users/{id}/permissions", plain.id), owner,
                Map.of("permissions", List.of(Map.of("code", "PAYOUT:VIEW", "scope", "OWN")))).andExpect(status().isOk());
        paid(row, login(plain.body), Map.of("paidOn", "2025-09-06", "mode", "CASH")).andExpect(status().isForbidden());
    }

    // ------------------------------------------------------------------------------------------ helpers

    record TestUser(UUID id, String token, Map<String, Object> body) {
    }

    /** Employee with investor, investment and payout rights (own scope). */
    private TestUser staff() throws Exception {
        int n = SEQ.incrementAndGet();
        Map<String, Object> body = Map.of("name", "Payout Staff " + n, "mobile", "92" + String.format("%08d", n),
                "email", "pay-staff" + n + "@test.local", "role", "EMPLOYEE", "password", "password-" + n);
        UUID id = UUID.fromString(json.readTree(send(post("/api/v1/users"), owner, body).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("id").asString());
        send(put("/api/v1/users/{id}/permissions", id), owner, Map.of("permissions", List.of(
                Map.of("code", "INVESTOR:VIEW", "scope", "OWN"), Map.of("code", "INVESTOR:CREATE"),
                Map.of("code", "INVESTMENT:VIEW", "scope", "OWN"), Map.of("code", "INVESTMENT:EDIT", "scope", "OWN"),
                Map.of("code", "INVESTMENT:CREATE"), Map.of("code", "PAYOUT:VIEW", "scope", "OWN"),
                Map.of("code", "PAYOUT:MARK_PAID")))).andExpect(status().isOk());
        return new TestUser(id, login(body), body);
    }

    private String login(Map<String, Object> body) throws Exception {
        return auth.login((String) body.get("mobile"), (String) body.get("password"), (String) body.get("email"));
    }

    private String investor(String token) throws Exception {
        int n = SEQ.incrementAndGet();
        return json.readTree(send(post("/api/v1/investors"), token,
                Map.of("nameEn", "Payout Investor " + n, "mobile", "85" + String.format("%08d", n)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString())
                .get("investor").get("id").asString();
    }

    private static Map<String, Object> monthly(String investDate) {
        return new HashMap<>(Map.of("type", "MONTHLY", "amount", 10 * LAKH, "rateBp", 200, "rateBasis", "PER_MONTH",
                "frequency", "MONTHLY", "payoutDay", 6, "investDate", investDate, "tenureType", "OPEN", "noticeDays", 30));
    }

    private String created(String token, String investor, Map<String, Object> terms) throws Exception {
        return json.readTree(send(post("/api/v1/investments"), token, Map.of("investorId", investor, "terms", terms,
                "mode", "NEFT", "payoutMode", "PHONEPE", "securityChequeId", cheque()))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asString();
    }

    /** Created by {@code token}'s user (the payout owner), activated by the owner. */
    private String activeInvestment(String token, String investor, Map<String, Object> terms) throws Exception {
        String id = created(token, investor, terms);
        mvc.perform(post("/api/v1/investments/" + id + "/activate").with(bearer(owner))).andExpect(status().isOk());
        return id;
    }

    private String cheque() throws Exception {
        if (bankAccount == null) {
            bankAccount = json.readTree(send(post("/api/v1/bank-accounts"), owner, Map.of("bank", "Payout Bank",
                    "accountNo", "5" + String.format("%010d", SEQ.incrementAndGet() + 9_000_000L), "ifsc", "SBIN0001234"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asString();
        }
        String no = String.valueOf(700_000 + SEQ.incrementAndGet());
        String book = json.readTree(send(post("/api/v1/cheque-books"), owner, Map.of("bankAccountId", bankAccount,
                "firstNo", no, "lastNo", no)).andExpect(status().isCreated()).andReturn().getResponse()
                .getContentAsString()).get("id").asString();
        return getJson("/api/v1/cheque-leaves?bookId=" + book, owner).get("content").get(0).get("id").asString();
    }

    private JsonNode list(String query, String token) throws Exception {
        return getJson("/api/v1/payouts" + query, token);
    }

    private ResultActions paid(String id, String token, Map<String, Object> body) throws Exception {
        return send(post("/api/v1/payouts/" + id + "/paid"), token, body);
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
