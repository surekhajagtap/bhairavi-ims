package in.bhairavi.app.support;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import in.bhairavi.app.identity.infra.OtpSender;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.context.annotation.Primary;

/** Captures login OTPs instead of emailing them. */
@TestComponent
@Primary
public class TestOtpSender implements OtpSender {

    private final Map<String, String> lastCodeByEmail = new ConcurrentHashMap<>();

    @Override
    public void send(String email, String name, String code) {
        lastCodeByEmail.put(email.toLowerCase(), code);
    }

    public String lastCode(String email) {
        return lastCodeByEmail.get(email.toLowerCase());
    }
}
