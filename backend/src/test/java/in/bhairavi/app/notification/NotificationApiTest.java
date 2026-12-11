package in.bhairavi.app.notification;

import static in.bhairavi.app.support.AuthClient.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import in.bhairavi.app.notification.application.NotificationDispatcher;
import in.bhairavi.app.support.AuthClient;
import in.bhairavi.app.support.IntegrationTest;
import in.bhairavi.app.support.TestOtpSender;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Alerts pipeline: NTF-01 (in-app + email), NTF-03 (preferences, email events), outbox retries, dedupe. */
class NotificationApiTest extends IntegrationTest {

    private static final AtomicInteger SEQ = new AtomicInteger(0);
    private static final long LAKH = 100_000L * 100;

    @MockitoBean
    JavaMailSender mail;

    @Autowired
    MockMvc mvc;
    @Autowired
    JsonMapper json;
    @Autowired
    TestOtpSender otp;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    NotificationDispatcher dispatcher;
    @Autowired
    NotificationFacade alerts;
    @Autowired
    TransactionTemplate tx;

    AuthClient auth;
    String owner;
    String bankAccount;

    @BeforeEach
    void setUp() throws Exception {
        resetMail();
        auth = new AuthClient(mvc, json, otp);
        owner = auth.loginOwner();
        // Send everything earlier tests (any class, same database) left in the queue, so each test sees only its rows.
        Instant later = Instant.now().plus(Duration.ofDays(1));
        for (int i = 0; i < 200 && dispatcher.dispatch(later) > 0; i++) {
            // keep draining
        }
        resetMail();
    }

    private void resetMail() {
        reset(mail);
        when(mail.createMimeMessage()).thenAnswer(i -> new MimeMessage((Session) null));
    }

    /** All text parts of an email (plain and HTML). */
    private static String allText(Part part) throws Exception {
        Object content = part.getContent();
        if (content instanceof String text) {
            return text;
        }
        StringBuilder out = new StringBuilder();
        if (content instanceof Multipart multi) {
            for (int i = 0; i < multi.getCount(); i++) {
                out.append(allText(multi.getBodyPart(i))).append('\n');
            }
        }
        return out.toString();
    }

    @Test
    void submittingAnInvestmentAlertsTheApproversInAppAndByEmail() throws Exception {
        TestUser emp = staff("EMPLOYEE");
        TestUser admin = staff("ADMIN");
        String inv = draft(emp.token);
        long before = unread(admin.token);
        postOk("/api/v1/investments/" + inv + "/submit", emp.token);

        JsonNode adminList = getJson("/api/v1/notifications", admin.token);
        assertThat(adminList.get("unread").asLong()).isEqualTo(before + 1);
        JsonNode item = adminList.get("items").get(0);
        assertThat(item.get("event").asString()).isEqualTo("INVESTMENT_APPROVAL_WAITING");
        assertThat(item.get("title").asString()).startsWith("Please check and approve: Alert Investor");
        assertThat(item.get("lines")).hasSize(1);
        assertThat(item.get("lines").get(0).get("amountPaise").asLong()).isEqualTo(10 * LAKH);
        assertThat(item.get("deepLink").asString()).isEqualTo("/investments/" + inv);
        assertThat(getJson("/api/v1/notifications", emp.token).get("items").findValuesAsString("event"))
                .doesNotContain("INVESTMENT_APPROVAL_WAITING"); // not to the sender

        dispatcher.dispatch(Instant.now());
        ArgumentCaptor<MimeMessage> sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mail, atLeastOnce()).send(sent.capture());
        assertThat(sent.getAllValues()).anySatisfy(m -> {
            assertThat(m.getAllRecipients()).extracting(Object::toString).containsExactly(admin.email);
            assertThat(m.getSubject()).startsWith("Bhairavi: Please check and approve:");
            String text = allText(m);
            assertThat(text).contains("Namaste Alert,").contains("/investments/" + inv).contains("Open in app")
                    .contains("<html>").contains("₹10,00,000.00");
        });
    }

    @Test
    void approvedAndSentBackGoToTheCreator() throws Exception {
        TestUser emp = staff("EMPLOYEE");
        String a = draft(emp.token);
        postOk("/api/v1/investments/" + a + "/submit", emp.token);
        send(post("/api/v1/investments/" + a + "/reject"), owner, Map.of("reason", "Wrong rate")).andExpect(status().isOk());
        String b = draft(emp.token);
        postOk("/api/v1/investments/" + b + "/submit", emp.token);
        postOk("/api/v1/investments/" + b + "/activate", owner);

        List<String> events = getJson("/api/v1/notifications", emp.token).get("items").findValuesAsString("event");
        assertThat(events).contains("INVESTMENT_SENT_BACK", "INVESTMENT_APPROVED");
        assertThat(getJson("/api/v1/notifications", emp.token).get("items").findValuesAsString("body"))
                .anySatisfy(text -> assertThat(text).contains("What to correct: Wrong rate"));
    }

    @Test
    void failedEmailIsRetriedWithBackoffThenGivenUp() throws Exception {
        TestUser emp = staff("EMPLOYEE");
        UUID id = sendDirect(emp.id, "retry-" + UUID.randomUUID());
        doThrow(new MailSendException("SMTP down")).when(mail).send(any(MimeMessage.class));
        Instant now = Instant.now();
        long[] waits = {1, 5, 15, 60};
        for (int attempt = 1; attempt <= 4; attempt++) {
            dispatcher.dispatch(now);
            Map<String, Object> row = outbox(id);
            assertThat(row).containsEntry("status", "PENDING").containsEntry("attempts", attempt);
            Instant next = ((java.sql.Timestamp) row.get("next_try_at")).toInstant();
            // The database keeps microseconds, so compare to the nearest minute.
            assertThat(Math.round(Duration.between(now, next).toMillis() / 60_000.0)).isEqualTo(waits[attempt - 1]);
            now = next;
        }
        dispatcher.dispatch(now);
        assertThat(outbox(id)).containsEntry("status", "FAILED").containsEntry("attempts", 5);
        assertThat((String) outbox(id).get("last_error")).contains("SMTP down");
    }

    @Test
    void usersChooseChannelsButImportantAlertsStayOn() throws Exception {
        TestUser emp = staff("EMPLOYEE");
        JsonNode prefs = getJson("/api/v1/notification-prefs", emp.token);
        assertThat(prefs.findValuesAsString("event")).contains("INVESTMENT_APPROVED", "PAYOUT_OVERDUE");

        send(put("/api/v1/notification-prefs"), emp.token, Map.of("prefs", List.of(Map.of("event", "INVESTMENT_APPROVED",
                "channels", Map.of("EMAIL", false, "WEB", true, "PUSH", true))))).andExpect(status().isOk());
        UUID quiet = sendDirect(emp.id, "pref-" + UUID.randomUUID());
        assertThat(jdbc.queryForObject("select count(*) from notification_outbox where notification_id = ?", Long.class, quiet))
                .isZero();

        send(put("/api/v1/notification-prefs"), emp.token, Map.of("prefs", List.of(Map.of("event", "PAYOUT_OVERDUE",
                "channels", Map.of("EMAIL", false))))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("NOTIFICATION_PREF_LOCKED"));
    }

    @Test
    void superAdminChoosesWhichEventsGoByEmail() throws Exception {
        TestUser emp = staff("EMPLOYEE");
        send(put("/api/v1/notification-settings/email-events"), emp.token, Map.of("events", Map.of("INVESTMENT_APPROVED", false)))
                .andExpect(status().isForbidden());
        send(put("/api/v1/notification-settings/email-events"), owner, Map.of("events", Map.of("INVESTMENT_APPROVED", false)))
                .andExpect(status().isOk());
        try {
            UUID id = sendDirect(emp.id, "org-" + UUID.randomUUID());
            assertThat(jdbc.queryForObject("select count(*) from notification_outbox where notification_id = ?", Long.class, id))
                    .isZero();
        } finally {
            send(put("/api/v1/notification-settings/email-events"), owner, Map.of("events", Map.of("INVESTMENT_APPROVED", true)))
                    .andExpect(status().isOk());
        }
    }

    @Test
    void sameDedupeKeyAlertsOnceAndReadOnlyTouchesMyAlerts() throws Exception {
        TestUser a = staff("EMPLOYEE");
        TestUser b = staff("EMPLOYEE");
        String key = "dedupe-" + UUID.randomUUID();
        sendDirect(a.id, key);
        sendDirect(a.id, key);
        assertThat(unread(a.token)).isEqualTo(1);

        UUID bAlert = sendDirect(b.id, "other-" + UUID.randomUUID());
        send(post("/api/v1/notifications/read"), a.token, Map.of("ids", List.of(bAlert))).andExpect(status().isOk())
                .andExpect(jsonPath("$.marked").value(0));
        assertThat(unread(b.token)).isEqualTo(1);
        send(post("/api/v1/notifications/read"), a.token, Map.of()).andExpect(jsonPath("$.marked").value(1));
        assertThat(unread(a.token)).isZero();
    }

    @Test
    void webPushIsOffUntilConfiguredAndSubscriptionsAreKept() throws Exception {
        TestUser a = staff("EMPLOYEE");
        mvc.perform(get("/api/v1/web-push/key").with(bearer(a.token))).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("WEB_PUSH_DISABLED"));
        String endpoint = "https://push.example/" + UUID.randomUUID();
        send(post("/api/v1/web-push/subscribe"), a.token, Map.of("endpoint", endpoint,
                "keys", Map.of("p256dh", "BPk", "auth", "au"))).andExpect(status().isNoContent());
        send(post("/api/v1/devices"), a.token, Map.of("token", "fcm-" + UUID.randomUUID())).andExpect(status().isNoContent());
        assertThat(jdbc.queryForObject("select count(*) from web_push_subscription where endpoint = ?", Long.class, endpoint))
                .isEqualTo(1);
        // Channels are off in this configuration, so no WEB / PUSH outbox rows are created.
        UUID id = sendDirect(a.id, "web-" + UUID.randomUUID());
        assertThat(jdbc.queryForList("select channel from notification_outbox where notification_id = ?", String.class, id))
                .containsExactly("EMAIL");
    }

    @Test
    void alertsNeedTheAlertRight() throws Exception {
        TestUser a = staff("EMPLOYEE");
        send(put("/api/v1/users/{id}/permissions", a.id), owner, Map.of("permissions", List.of())).andExpect(status().isOk());
        String token = auth.login(a.mobile, a.password, a.email);
        mvc.perform(get("/api/v1/notifications").with(bearer(token))).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/notification-prefs").with(bearer(token))).andExpect(status().isForbidden());
        send(post("/api/v1/web-push/subscribe"), token, Map.of("endpoint", "https://x", "keys", Map.of("p256dh", "a", "auth", "b")))
                .andExpect(status().isForbidden());
    }

    // ------------------------------------------------------------------------------------------ helpers

    record TestUser(UUID id, String token, String mobile, String password, String email) {
    }

    private TestUser staff(String role) throws Exception {
        int n = SEQ.incrementAndGet();
        String mobile = "91" + String.format("%08d", n);
        String email = "alert" + n + "@test.local";
        String password = "password-" + n;
        Map<String, Object> body = Map.of("name", "Alert Staff " + n, "mobile", mobile, "email", email, "role", role,
                "password", password);
        UUID id = UUID.fromString(json.readTree(send(post("/api/v1/users"), owner, body).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("id").asString());
        if (role.equals("EMPLOYEE")) {
            List<Map<String, Object>> perms = new ArrayList<>(List.of(
                    Map.of("code", "INVESTOR:VIEW", "scope", "OWN"), Map.of("code", "INVESTOR:CREATE"),
                    Map.of("code", "INVESTMENT:VIEW", "scope", "OWN"), Map.of("code", "INVESTMENT:EDIT", "scope", "OWN"),
                    Map.of("code", "INVESTMENT:CREATE"), Map.of("code", "NOTIFICATION:VIEW")));
            send(put("/api/v1/users/{id}/permissions", id), owner, Map.of("permissions", perms)).andExpect(status().isOk());
        }
        return new TestUser(id, auth.login(mobile, password, email), mobile, password, email);
    }

    private UUID sendDirect(UUID user, String key) {
        tx.executeWithoutResult(s -> alerts.send(NotificationEvent.INVESTMENT_APPROVED, List.of(user), "Test alert",
                "Body", "/investments", "TEST", null, key));
        return jdbc.queryForObject("select id from notification where user_id = ? and dedupe_key = ?", UUID.class, user, key);
    }

    private Map<String, Object> outbox(UUID notificationId) {
        return jdbc.queryForMap("select status, attempts, next_try_at, last_error from notification_outbox "
                + "where notification_id = ? and channel = 'EMAIL'", notificationId);
    }

    private long unread(String token) throws Exception {
        return getJson("/api/v1/notifications/unread-count", token).get("unread").asLong();
    }

    private String draft(String token) throws Exception {
        int n = SEQ.incrementAndGet();
        String investor = json.readTree(send(post("/api/v1/investors"), token,
                Map.of("nameEn", "Alert Investor " + n, "mobile", "84" + String.format("%08d", n)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString())
                .get("investor").get("id").asString();
        Map<String, Object> terms = new HashMap<>(Map.of("type", "MONTHLY", "amount", 10 * LAKH, "rateBp", 200,
                "rateBasis", "PER_MONTH", "frequency", "MONTHLY", "payoutDay", 6, "investDate", "2025-08-27",
                "tenureType", "OPEN", "noticeDays", 30));
        return json.readTree(send(post("/api/v1/investments"), token, Map.of("investorId", investor, "terms", terms,
                "mode", "NEFT", "securityChequeId", cheque())).andExpect(status().isCreated()).andReturn().getResponse()
                .getContentAsString()).get("id").asString();
    }

    private String cheque() throws Exception {
        if (bankAccount == null) {
            bankAccount = json.readTree(send(post("/api/v1/bank-accounts"), owner, Map.of("bank", "Alert Bank",
                    "accountNo", "6" + String.format("%010d", SEQ.incrementAndGet() + 3_000_000L), "ifsc", "SBIN0001234"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asString();
        }
        String no = String.valueOf(800_000 + SEQ.incrementAndGet());
        String book = json.readTree(send(post("/api/v1/cheque-books"), owner, Map.of("bankAccountId", bankAccount,
                "firstNo", no, "lastNo", no)).andExpect(status().isCreated()).andReturn().getResponse()
                .getContentAsString()).get("id").asString();
        return getJson("/api/v1/cheque-leaves?bookId=" + book, owner).get("content").get(0).get("id").asString();
    }

    private void postOk(String path, String token) throws Exception {
        mvc.perform(post(path).with(bearer(token))).andExpect(status().isOk());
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
