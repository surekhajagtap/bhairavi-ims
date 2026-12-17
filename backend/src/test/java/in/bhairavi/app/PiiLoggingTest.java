package in.bhairavi.app;

import static in.bhairavi.app.support.AuthClient.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import in.bhairavi.app.support.AuthClient;
import in.bhairavi.app.support.IntegrationTest;
import in.bhairavi.app.support.TestOtpSender;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

/** NFR-04: Aadhaar, PAN and bank account numbers never reach the logs or the activity log in full. */
@ExtendWith(OutputCaptureExtension.class)
class PiiLoggingTest extends IntegrationTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    JsonMapper json;
    @Autowired
    TestOtpSender otp;
    @Autowired
    JdbcTemplate jdbc;

    @Test
    void personalNumbersAreNeverLoggedInFull(CapturedOutput output) throws Exception {
        String owner = new AuthClient(mvc, json, otp).loginOwner();
        String aadhaar = "987654321098";
        String pan = "QWERT9876Z";
        String account = "50100987654321";
        String body = json.writeValueAsString(Map.of("nameEn", "Pii Check", "mobile", "7612345678", "aadhaar", aadhaar,
                "pan", pan, "bankAccount", account, "ifsc", "HDFC0001234"));
        String id = json.readTree(mvc.perform(post("/api/v1/investors").with(bearer(owner))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("investor").get("id").asString();
        mvc.perform(get("/api/v1/investors/" + id).with(bearer(owner))).andExpect(status().isOk());
        // A bad request with the same numbers (validation error) must not echo them into the log either.
        mvc.perform(post("/api/v1/investors").with(bearer(owner)).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("nameEn", "", "aadhaar", aadhaar, "pan", pan))));

        assertThat(output.getAll()).doesNotContain(aadhaar, pan, account);
        String audit = String.join("\n", jdbc.queryForList(
                "select coalesce(before_json::text, '') || coalesce(after_json::text, '') from audit_log where entity_id = ?::uuid",
                String.class, id));
        assertThat(audit).isNotEmpty().doesNotContain(aadhaar, pan, account).contains("XXXX XXXX 1098"); // masked, last 4 digits only
        // Stored encrypted, not as plain text.
        String stored = jdbc.queryForObject("select aadhaar_enc || pan_enc || bank_account_enc from investor where id = ?::uuid",
                String.class, id);
        assertThat(stored).doesNotContain(aadhaar, pan, account);
    }
}
