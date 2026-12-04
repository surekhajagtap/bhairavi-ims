package in.bhairavi.app.settings.infra;

import in.bhairavi.app.settings.application.SettingsService;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class SettingsInitializer implements ApplicationRunner {

    private final SettingsService settings;

    SettingsInitializer(SettingsService settings) {
        this.settings = settings;
    }

    @Override
    public void run(ApplicationArguments args) {
        settings.ensureExists();
    }
}
