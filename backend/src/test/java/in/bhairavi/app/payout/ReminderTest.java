package in.bhairavi.app.payout;

import static in.bhairavi.app.support.AuthClient.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import in.bhairavi.app.investor.InvestorEvents;
import in.bhairavi.app.investor.application.InvestorReminders;
import in.bhairavi.app.payout.application.PayoutReminders;
import in.bhairavi.app.support.AuthClient;
import in.bhairavi.app.support.IntegrationTest;
import in.bhairavi.app.support.TestOtpSender;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Daily reminders (PAY-04, PAY-05, NTF-02 birthdays / anniversaries) with fixed business dates. Other tests share the
 * database, so every check looks at a staff user (or Admin) created here.
 */
@RecordApplicationEvents
class ReminderTest extends IntegrationTest {

    private static final AtomicInteger SEQ = new AtomicInteger(500);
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
    PayoutReminders payoutReminders;
    @Autowired
    InvestorReminders investorReminders;
    @Autowired
    ApplicationEvents events;

    AuthClient auth;
    String owner;
    String bankAccount;

    @BeforeEach
    void setUp() throws Exception {
        auth = new AuthClient(mvc, json, otp);
        owner = auth.loginOwner();
    }

    /** PRD 6 acceptance: payout due 6 Jan → alert to the creator and Admin on 4 Jan at the morning time. */
    @Test
    void payoutDueOnSixthIsRemindedOnTheFourthOnce() throws Exception {
        TestUser staff = staff("EMPLOYEE");
        TestUser admin = staff("ADMIN");
        String investor = investor(staff.token, Map.of());
        String inv = activeInvestment(staff.token, investor, monthly("2026-12-06", 6)); // first payout 6 Jan 2027

        payoutReminders.morning(LocalDate.of(2027, 1, 3));
        assertThat(alerts(staff.id, "PAYOUT_DUE")).isEmpty();

        payoutReminders.morning(LocalDate.of(2027, 1, 4));
        List<Map<String, Object>> mine = alerts(staff.id, "PAYOUT_DUE");
        assertThat(mine).hasSize(1);
        assertThat((String) mine.get(0).get("title")).startsWith("Payment due on Wednesday, 6 Jan 2027: Reminder Investor");
        assertThat((String) mine.get(0).get("body")).startsWith("Please pay this investor on Wednesday, 6 Jan 2027:\n• Reminder Investor")
                .contains("– ₹20,000.00 (Note No. MOIN").endsWith(" · Pay by PhonePe)");
        assertThat(mine.get(0).get("deep_link")).isEqualTo("/investments/" + inv);
        assertThat(alerts(admin.id, "PAYOUT_DUE")).hasSize(1); // Admin too (may list other payouts of that day)
        assertThat(jdbc.queryForObject("""
                select count(*) from notification n join app_user u on u.id = n.user_id
                where u.role = 'SUPER_ADMIN' and n.event = 'PAYOUT_DUE' and n.dedupe_key = 'DUE_SOON:2027-01-04'
                """, Long.class)).isEqualTo(1);
        assertThat(events.stream(PayoutEvents.ReminderRaised.class)
                .filter(e -> e.investmentId().toString().equals(inv))).singleElement()
                .satisfies(e -> {
                    assertThat(e.reason()).isEqualTo(PayoutEvents.Reason.DUE_SOON);
                    assertThat(e.dueDate()).isEqualTo(LocalDate.of(2027, 1, 6));
                });

        payoutReminders.morning(LocalDate.of(2027, 1, 4)); // the job runs again: nothing new
        assertThat(alerts(staff.id, "PAYOUT_DUE")).hasSize(1);
        assertThat(alerts(admin.id, "PAYOUT_DUE")).hasSize(1);

        // TASK-08: one automatic to-do for the creator, due at closing time on 6 Jan; closed when marked paid.
        List<Map<String, Object>> todos = jdbc.queryForList("select id, title, details, status, assigner_id from task "
                + "where assignee_id = ? and auto_key like 'PAYOUT:%'", staff.id);
        assertThat(todos).hasSize(1);
        assertThat((String) todos.get(0).get("title")).startsWith("Pay Reminder Investor").endsWith("₹20,000.00");
        assertThat((String) todos.get(0).get("details")).startsWith("Pay by PhonePe. Note No. MOIN")
                .contains("Due on Wednesday, 6 Jan 2027");
        assertThat(todos.get(0).get("assigner_id")).isNull();
        String payout = getJson("/api/v1/payouts?investmentId=" + inv, owner).get("content").get(0).get("id").asString();
        send(post("/api/v1/payouts/" + payout + "/paid"), owner, Map.of("paidOn", LocalDate.now().minusDays(1).toString(),
                "mode", "PHONEPE", "ref", "T123")).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("select status from task where id = ?", String.class, todos.get(0).get("id")))
                .isEqualTo("CLOSED");
    }

    @Test
    void manyPayoutsOnOneDayAreOneAlert() throws Exception {
        TestUser staff = staff("EMPLOYEE");
        String investor = investor(staff.token, Map.of());
        activeInvestment(staff.token, investor, monthly("2026-12-06", 9));
        activeInvestment(staff.token, investor, monthly("2026-12-07", 9));

        payoutReminders.morning(LocalDate.of(2027, 1, 7));
        List<Map<String, Object>> mine = alerts(staff.id, "PAYOUT_DUE");
        assertThat(mine).hasSize(1);
        assertThat(mine.get(0).get("title")).isEqualTo("2 payments due on Saturday, 9 Jan 2027");
        // One investor per line, then the total (owner, 11 Dec 2026).
        String[] body = ((String) mine.get(0).get("body")).split("\n");
        assertThat(body).hasSize(4);
        assertThat(body[0]).isEqualTo("Please pay these 2 investors on Saturday, 9 Jan 2027:");
        assertThat(body[1]).startsWith("• Reminder Investor").contains("– ₹20,000.00 (Note No. MOIN")
                .endsWith(" · Pay by PhonePe)");
        assertThat(body[2]).startsWith("• Reminder Investor").contains("– ₹20,000.00 (Note No. MOIN");
        assertThat(body[3]).isEqualTo("Total: ₹40,000.00");
        assertThat(mine.get(0).get("deep_link")).isEqualTo("/payouts?due=WEEK");
        JsonNode item = getJson("/api/v1/notifications", staff.token).get("items").get(0);
        assertThat(item.get("lines")).hasSize(2);
        assertThat(item.get("totalPaise").asLong()).isEqualTo(4_000_000L);
        assertThat(item.get("lines").get(0).get("link").asString()).startsWith("/investments/");
    }

    @Test
    void stillUnpaidTheMorningAfterIsEscalatedButPaidIsNot() throws Exception {
        TestUser staff = staff("EMPLOYEE");
        TestUser other = staff("EMPLOYEE");
        activeInvestment(staff.token, investor(staff.token, Map.of()), monthly("2026-12-12", 12));
        String paidInv = activeInvestment(other.token, investor(other.token, Map.of()), monthly("2026-12-12", 12));
        String row = getJson("/api/v1/payouts?investmentId=" + paidInv, owner).get("content").get(0).get("id").asString();
        send(post("/api/v1/payouts/" + row + "/paid"), owner, Map.of("paidOn", LocalDate.now().minusDays(1).toString(),
                "mode", "UPI", "ref", "UTR123")).andExpect(status().isOk());
        assertThat(events.stream(PayoutEvents.Paid.class).filter(e -> e.payoutId().toString().equals(row))).hasSize(1);

        payoutReminders.morning(LocalDate.of(2027, 1, 12)); // due today: not late yet
        assertThat(alerts(staff.id, "PAYOUT_OVERDUE")).isEmpty();

        // All reminders go in the morning batch (owner, 11 Dec 2026): the next morning, it is "not paid yet".
        payoutReminders.morning(LocalDate.of(2027, 1, 13));
        List<Map<String, Object>> mine = alerts(staff.id, "PAYOUT_OVERDUE");
        assertThat(mine).hasSize(1);
        assertThat((String) mine.get(0).get("title")).startsWith("Not paid yet: Reminder Investor");
        assertThat((String) mine.get(0).get("body"))
                .startsWith("This payment was due yesterday, Tuesday, 12 Jan 2027, and is still not paid.");
        assertThat(mine.get(0).get("critical")).isEqualTo(true);
        assertThat(alerts(other.id, "PAYOUT_OVERDUE")).isEmpty();

        payoutReminders.morning(LocalDate.of(2027, 1, 13));
        assertThat(alerts(staff.id, "PAYOUT_OVERDUE")).hasSize(1);
    }

    @Test
    void maturityTwoDaysBeforeAndOnTheDay() throws Exception {
        TestUser staff = staff("EMPLOYEE");
        TestUser admin = staff("ADMIN");
        Map<String, Object> fixed = new HashMap<>(Map.of("type", "FIXED", "amount", 5 * LAKH, "investDate", "2025-10-11",
                "tenureType", "FIXED_MONTHS", "tenureMonths", 42, "maturityAmount", 10 * LAKH));
        activeInvestment(staff.token, investor(staff.token, Map.of()), fixed); // matures 11 Apr 2029

        payoutReminders.morning(LocalDate.of(2029, 4, 8));
        assertThat(alerts(staff.id, "MATURITY_DUE")).isEmpty();
        payoutReminders.morning(LocalDate.of(2029, 4, 9));
        payoutReminders.morning(LocalDate.of(2029, 4, 10));
        payoutReminders.morning(LocalDate.of(2029, 4, 11));
        List<Map<String, Object>> mine = alerts(staff.id, "MATURITY_DUE");
        assertThat(mine).extracting(m -> (String) m.get("title"))
                .satisfiesExactly(t -> assertThat(t).startsWith("Investment ends on Wednesday, 11 Apr 2029:"),
                        t -> assertThat(t).startsWith("Investment ends today:"));
        assertThat((String) mine.get(0).get("body")).contains("ready to give back").contains("– ₹10,00,000.00");
        assertThat(alerts(admin.id, "MATURITY_DUE")).hasSize(2);
        assertThat(alerts(staff.id, "PAYOUT_DUE")).isEmpty(); // a maturity is not also a "payout due" alert
    }

    @Test
    void birthdaysAndAnniversariesGoToTheCreatorOnTheDay() throws Exception {
        TestUser staff = staff("EMPLOYEE");
        String ramesh = investor(staff.token, Map.of("dob", "1980-03-15", "anniversary", "2005-05-20"));
        String leap = investor(staff.token, Map.of("dob", "1984-02-29"));

        investorReminders.morning(LocalDate.of(2027, 3, 15));
        investorReminders.morning(LocalDate.of(2027, 3, 15)); // again: nothing new
        List<Map<String, Object>> b = alerts(staff.id, "BIRTHDAY");
        assertThat(b).hasSize(1);
        assertThat((String) b.get(0).get("title")).startsWith("Birthday today: Reminder Investor");
        assertThat(b.get(0).get("deep_link")).isEqualTo("/investors/" + ramesh);

        assertThat(jdbc.queryForList("select title from task where assignee_id = ? and entity_id = ?::uuid",
                String.class, staff.id, ramesh)).singleElement()
                .satisfies(t -> assertThat(t).startsWith("Call and wish Reminder Investor").endsWith("– birthday today"));

        investorReminders.morning(LocalDate.of(2027, 5, 20));
        assertThat(alerts(staff.id, "ANNIVERSARY")).singleElement()
                .satisfies(a -> assertThat((String) a.get("title")).startsWith("Wedding anniversary today:"));

        investorReminders.morning(LocalDate.of(2027, 2, 28)); // 29 Feb birthday in a normal year
        assertThat(alerts(staff.id, "BIRTHDAY")).hasSize(2);
        assertThat(events.stream(InvestorEvents.OccasionToday.class)
                .filter(e -> e.investorId().toString().equals(leap))).singleElement()
                .satisfies(e -> assertThat(e.onDate()).isEqualTo(LocalDate.of(2027, 2, 28)));
    }

    // ------------------------------------------------------------------------------------------ helpers

    private List<Map<String, Object>> alerts(UUID user, String event) {
        return jdbc.queryForList("select title, body, deep_link, critical, dedupe_key from notification "
                + "where user_id = ? and event = ? order by created_at, title", user, event);
    }

    record TestUser(UUID id, String token) {
    }

    private TestUser staff(String role) throws Exception {
        int n = SEQ.incrementAndGet();
        Map<String, Object> body = Map.of("name", "Reminder " + role + " " + n, "mobile", "89" + String.format("%08d", n),
                "email", "reminder" + n + "@test.local", "role", role, "password", "password-" + n);
        UUID id = UUID.fromString(json.readTree(send(post("/api/v1/users"), owner, body).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("id").asString());
        send(put("/api/v1/users/{id}/permissions", id), owner, Map.of("permissions", List.of(
                Map.of("code", "INVESTOR:VIEW", "scope", "OWN"), Map.of("code", "INVESTOR:CREATE"),
                Map.of("code", "INVESTMENT:VIEW", "scope", "OWN"), Map.of("code", "INVESTMENT:EDIT", "scope", "OWN"),
                Map.of("code", "INVESTMENT:CREATE"), Map.of("code", "PAYOUT:VIEW", "scope", "OWN"),
                Map.of("code", "NOTIFICATION:VIEW")))).andExpect(status().isOk());
        return new TestUser(id, auth.login((String) body.get("mobile"), (String) body.get("password"), (String) body.get("email")));
    }

    private String investor(String token, Map<String, Object> extra) throws Exception {
        int n = SEQ.incrementAndGet();
        Map<String, Object> body = new HashMap<>(extra);
        body.put("nameEn", "Reminder Investor " + n);
        body.put("mobile", "83" + String.format("%08d", n));
        return json.readTree(send(post("/api/v1/investors"), token, body).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("investor").get("id").asString();
    }

    private static Map<String, Object> monthly(String investDate, int payoutDay) {
        return new HashMap<>(Map.of("type", "MONTHLY", "amount", 10 * LAKH, "rateBp", 200, "rateBasis", "PER_MONTH",
                "frequency", "MONTHLY", "payoutDay", payoutDay, "investDate", investDate, "tenureType", "OPEN",
                "noticeDays", 30));
    }

    private String activeInvestment(String token, String investor, Map<String, Object> terms) throws Exception {
        String id = json.readTree(send(post("/api/v1/investments"), token, Map.of("investorId", investor, "terms", terms,
                "mode", "NEFT", "payoutMode", "PHONEPE", "securityChequeId", cheque()))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asString();
        mvc.perform(post("/api/v1/investments/" + id + "/activate").with(bearer(owner))).andExpect(status().isOk());
        return id;
    }

    private String cheque() throws Exception {
        if (bankAccount == null) {
            bankAccount = json.readTree(send(post("/api/v1/bank-accounts"), owner, Map.of("bank", "Reminder Bank",
                    "accountNo", "6" + String.format("%010d", SEQ.incrementAndGet() + 8_000_000L), "ifsc", "SBIN0001234"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asString();
        }
        String no = String.valueOf(800_000 + SEQ.incrementAndGet());
        String book = json.readTree(send(post("/api/v1/cheque-books"), owner, Map.of("bankAccountId", bankAccount,
                "firstNo", no, "lastNo", no)).andExpect(status().isCreated()).andReturn().getResponse()
                .getContentAsString()).get("id").asString();
        return getJson("/api/v1/cheque-leaves?bookId=" + book, owner).get("content").get(0).get("id").asString();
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
