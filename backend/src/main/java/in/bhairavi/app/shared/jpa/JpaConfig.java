package in.bhairavi.app.shared.jpa;

import java.time.Clock;
import java.util.Optional;
import java.util.UUID;

import in.bhairavi.app.shared.security.CurrentActor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.auditing.DateTimeProvider;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

@Configuration(proxyBeanMethods = false)
@EnableJpaAuditing(auditorAwareRef = "currentActorAuditor", dateTimeProviderRef = "clockDateTimeProvider")
class JpaConfig {

    @Bean
    AuditorAware<UUID> currentActorAuditor() {
        return CurrentActor::userId;
    }

    @Bean
    DateTimeProvider clockDateTimeProvider(Clock clock) {
        return () -> Optional.of(clock.instant());
    }
}
