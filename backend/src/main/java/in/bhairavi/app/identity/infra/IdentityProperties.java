package in.bhairavi.app.identity.infra;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("bhairavi.identity")
public record IdentityProperties(
        String jwtSecret,
        Duration accessTokenTtl,
        Duration webRefreshTtl,
        Duration mobileRefreshTtl,
        Duration webIdleTimeout,
        Duration otpTtl,
        int loginAttempts,
        Duration loginWindow,
        boolean secureCookies,
        String mailFrom,
        Seed seed) {

    public record Seed(String name, String email, String mobile, String password) {
        public boolean isComplete() {
            return notBlank(name) && notBlank(mobile) && notBlank(password) && notBlank(email);
        }
    }

    public IdentityProperties {
        accessTokenTtl = or(accessTokenTtl, Duration.ofMinutes(15));
        webRefreshTtl = or(webRefreshTtl, Duration.ofDays(30));
        mobileRefreshTtl = or(mobileRefreshTtl, Duration.ofDays(90));
        webIdleTimeout = or(webIdleTimeout, Duration.ofMinutes(30));
        otpTtl = or(otpTtl, Duration.ofMinutes(5));
        loginAttempts = loginAttempts <= 0 ? 5 : loginAttempts;
        loginWindow = or(loginWindow, Duration.ofMinutes(15));
        mailFrom = notBlank(mailFrom) ? mailFrom : "no-reply@localhost";
        seed = seed == null ? new Seed(null, null, null, null) : seed;
    }

    private static Duration or(Duration d, Duration fallback) {
        return d == null ? fallback : d;
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }
}
