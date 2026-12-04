package in.bhairavi.app.identity.infra;

import in.bhairavi.app.identity.application.UserService;
import in.bhairavi.app.identity.domain.Role;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** Creates the Super Admin from SEED_SUPERADMIN_* on first start, if none exists. */
@Component
class SuperAdminSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SuperAdminSeeder.class);

    private final AppUserRepository users;
    private final UserService userService;
    private final IdentityProperties props;

    SuperAdminSeeder(AppUserRepository users, UserService userService, IdentityProperties props) {
        this.users = users;
        this.userService = userService;
        this.props = props;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (users.existsByRoleAndDeletedAtIsNull(Role.SUPER_ADMIN)) {
            return;
        }
        IdentityProperties.Seed seed = props.seed();
        if (!seed.isComplete()) {
            log.warn("No Super Admin exists. Set SEED_SUPERADMIN_NAME, _EMAIL, _MOBILE and _PASSWORD and restart.");
            return;
        }
        if (seed.password().length() < 8) {
            throw new IllegalStateException("SEED_SUPERADMIN_PASSWORD must be at least 8 characters");
        }
        var user = userService.createSuperAdmin(seed.name(), seed.mobile(), seed.email(), seed.password());
        log.info("Created Super Admin {}", user.getId());
    }
}
