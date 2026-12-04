package in.bhairavi.app.identity.infra;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import org.springframework.stereotype.Component;

/**
 * Login rate limit (NFR-03): 5 attempts per 15 minutes per login name and per IP address. In memory: the API runs
 * as a single instance (TRD section 8).
 */
@Component
public class LoginRateLimiter {

    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();
    private final int attempts;
    private final Duration window;

    LoginRateLimiter(IdentityProperties props) {
        this.attempts = props.loginAttempts();
        this.window = props.loginWindow();
    }

    /** Takes one attempt for each key. Returns seconds to wait if any key is exhausted, else 0. */
    public long tryAttempt(String... keys) {
        long wait = 0;
        for (String key : keys) {
            ConsumptionProbe probe = bucket(key).tryConsumeAndReturnRemaining(1);
            if (!probe.isConsumed()) {
                wait = Math.max(wait, Duration.ofNanos(probe.getNanosToWaitForRefill()).toSeconds() + 1);
            }
        }
        return wait;
    }

    /** A successful login clears the per-user counter (the per-IP counter keeps running). */
    public void reset(String key) {
        buckets.remove(key);
    }

    private Bucket bucket(String key) {
        if (buckets.size() > 10_000) {
            buckets.clear(); // crude bound; about 10 users in practice
        }
        return buckets.computeIfAbsent(key, k -> Bucket.builder()
                .addLimit(Bandwidth.builder().capacity(attempts).refillIntervally(attempts, window).build())
                .build());
    }
}
