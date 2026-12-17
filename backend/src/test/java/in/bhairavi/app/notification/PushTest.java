package in.bhairavi.app.notification;

import static in.bhairavi.app.support.AuthClient.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import in.bhairavi.app.notification.application.NotificationDispatcher;
import in.bhairavi.app.notification.application.PushGateway;
import in.bhairavi.app.support.AuthClient;
import in.bhairavi.app.support.IntegrationTest;
import in.bhairavi.app.support.TestOtpSender;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/** Android push (NTF-01, TRD 6.6) with a fake Firebase: every phone gets it, a dead phone is forgotten, retries. */
@TestPropertySource(properties = "bhairavi.notifications.fcm.enabled=true")
@Import(PushTest.FakeFirebase.class)
class PushTest extends IntegrationTest {

    /** Records sends; "dead-…" tokens are gone, "down-…" tokens fail. */
    @TestConfiguration
    static class FakeFirebase {
        static final List<String> SENT = new CopyOnWriteArrayList<>();

        @Bean
        PushGateway fakePush() {
            return (token, title, body, link, tag) -> {
                if (token.startsWith("dead-")) {
                    throw new PushGateway.DeadTokenException("UNREGISTERED");
                }
                if (token.startsWith("down-")) {
                    throw new IllegalStateException("FCM unavailable");
                }
                SENT.add(token + "|" + title + "|" + link);
            };
        }
    }

    private static final AtomicInteger SEQ = new AtomicInteger(1300);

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

    @BeforeEach
    void setUp() throws Exception {
        auth = new AuthClient(mvc, json, otp);
        owner = auth.loginOwner();
        org.mockito.Mockito.when(mail.createMimeMessage()).thenAnswer(i -> new jakarta.mail.internet.MimeMessage((jakarta.mail.Session) null));
        for (int i = 0; i < 200 && dispatcher.dispatch(Instant.now().plus(Duration.ofDays(1))) > 0; i++) {
            // send what earlier tests left
        }
        FakeFirebase.SENT.clear();
    }

    @Test
    void everyPhoneGetsItAndADeadPhoneIsForgotten() throws Exception {
        Staff s = staff();
        device(s, "good-" + s.n);
        device(s, "dead-" + s.n);
        UUID id = alert(s.id);

        dispatcher.dispatch(Instant.now());
        assertThat(FakeFirebase.SENT).containsExactly("good-" + s.n + "|Payment due|/payouts");
        assertThat(jdbc.queryForList("select token from device_token where user_id = ?", String.class, s.id))
                .containsExactly("good-" + s.n);
        assertThat(push(id)).containsEntry("status", "SENT");
    }

    @Test
    void firebaseDownIsTriedAgainLater() throws Exception {
        Staff s = staff();
        device(s, "down-" + s.n);
        UUID id = alert(s.id);
        dispatcher.dispatch(Instant.now());
        assertThat(push(id)).containsEntry("status", "PENDING").containsEntry("attempts", 1);
        assertThat((String) push(id).get("last_error")).contains("FCM unavailable");
    }

    @Test
    void noPhoneNoPush() throws Exception {
        Staff s = staff();
        UUID id = alert(s.id);
        assertThat(jdbc.queryForObject("select count(*) from notification_outbox where notification_id = ? and channel = 'PUSH'",
                Long.class, id)).isZero();
    }

    // ------------------------------------------------------------------------------------------ helpers

    record Staff(UUID id, String token, int n) {
    }

    private Staff staff() throws Exception {
        int n = SEQ.incrementAndGet();
        String mobile = "78" + String.format("%08d", n);
        String email = "push" + n + "@test.local";
        Map<String, Object> body = Map.of("name", "Push Staff " + n, "mobile", mobile, "email", email, "role", "EMPLOYEE",
                "password", "password-" + n);
        UUID id = UUID.fromString(json.readTree(mvc.perform(post("/api/v1/users").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)).with(bearer(owner))).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("id").asString());
        return new Staff(id, auth.login(mobile, "password-" + n, email), n);
    }

    private void device(Staff s, String token) throws Exception {
        mvc.perform(post("/api/v1/devices").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("token", token, "platform", "ANDROID"))).with(bearer(s.token)))
                .andExpect(status().isNoContent());
    }

    private UUID alert(UUID user) {
        String key = "push-" + UUID.randomUUID();
        tx.executeWithoutResult(t -> alerts.send(NotificationEvent.PAYOUT_DUE, Set.of(user), "Payment due", "Body",
                "/payouts", "TEST", null, key));
        return jdbc.queryForObject("select id from notification where user_id = ? and dedupe_key = ?", UUID.class, user, key);
    }

    private Map<String, Object> push(UUID notificationId) {
        return jdbc.queryForMap("select status, attempts, last_error from notification_outbox where notification_id = ? "
                + "and channel = 'PUSH'", notificationId);
    }
}
