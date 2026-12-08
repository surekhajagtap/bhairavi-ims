package in.bhairavi.app.shared.pii;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

/** PII keys, cipher and lookup hasher. The key is required in the {@code prod} profile (startup fails without it). */
@Configuration(proxyBeanMethods = false)
class PiiConfig {

    @Bean
    PiiKeys piiKeys(PiiProperties props, Environment env) {
        return PiiKeys.from(props.encryptionKey(), env.acceptsProfiles(Profiles.of("prod")));
    }

    @Bean
    PiiCipher piiCipher(PiiKeys keys) {
        return new PiiCipher(keys);
    }

    @Bean
    PiiHasher piiHasher(PiiKeys keys) {
        return new PiiHasher(keys);
    }
}
