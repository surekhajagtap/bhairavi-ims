package in.bhairavi.app.support;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Logs users in through the real API (including the OTP step) for integration tests. */
public class AuthClient {

    private static final AtomicInteger IP = new AtomicInteger(1);

    private final MockMvc mvc;
    private final JsonMapper json;
    private final TestOtpSender otp;

    public AuthClient(MockMvc mvc, JsonMapper json, TestOtpSender otp) {
        this.mvc = mvc;
        this.json = json;
        this.otp = otp;
    }

    /** A distinct client IP per call so tests do not share the per-IP login limit. */
    public static RequestPostProcessor freshIp() {
        int n = IP.getAndIncrement();
        return r -> {
            r.setRemoteAddr("10.0." + (n / 250) + "." + (n % 250 + 1));
            return r;
        };
    }

    public static String newDeviceId() {
        return "test-device-" + UUID.randomUUID();
    }

    public JsonNode post(String path, Object body) throws Exception {
        String res = mvc.perform(MockMvcRequestBuildersHolder.json(path, json.writeValueAsString(body)).with(freshIp()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(res);
    }

    /** Full login on a new device: password, then the emailed OTP. Returns the access token. */
    public String login(String login, String password, String email) throws Exception {
        return loginSession(login, password, email, newDeviceId(), "MOBILE").get("accessToken").asString();
    }

    public JsonNode loginSession(String login, String password, String email, String deviceId, String clientType)
            throws Exception {
        JsonNode first = post("/api/v1/auth/login", Map.of("login", login, "password", password,
                "deviceId", deviceId, "clientType", clientType));
        if ("OK".equals(first.get("status").asString())) {
            return first;
        }
        return post("/api/v1/auth/otp/verify", Map.of("challengeId", first.get("otpChallengeId").asString(),
                "code", otp.lastCode(email), "deviceId", deviceId, "clientType", clientType));
    }

    public String loginOwner() throws Exception {
        return login(IntegrationTest.OWNER_MOBILE, IntegrationTest.OWNER_PASSWORD_LOGIN, IntegrationTest.OWNER_EMAIL);
    }

    public static RequestPostProcessor bearer(String token) {
        return r -> {
            r.addHeader("Authorization", "Bearer " + token);
            return r;
        };
    }

    static final class MockMvcRequestBuildersHolder {
        static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder json(String path,
                String body) {
            return org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(path)
                    .contentType(MediaType.APPLICATION_JSON).content(body);
        }
    }
}
