package in.bhairavi.app.support;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

/**
 * Base for integration tests: real PostgreSQL 16 in Docker (no H2), with the same two roles as production:
 * the owner runs Flyway, the app connects as the restricted runtime role.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestOtpSender.class)
public abstract class IntegrationTest {

    public static final String OWNER_NAME = "Test Owner";
    public static final String OWNER_EMAIL = "owner@test.local";
    public static final String OWNER_MOBILE = "9800000001";
    public static final String OWNER_PASSWORD_LOGIN = "owner-secret-1";

    protected static final String OWNER = "bhairavi_owner";
    protected static final String OWNER_PASSWORD = "owner_test_pw";
    protected static final String APP_USER = "bhairavi_app";
    protected static final String APP_PASSWORD = "app_test_pw";

    protected static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine")
            .withDatabaseName("bhairavi")
            .withUsername(OWNER)
            .withPassword(OWNER_PASSWORD)
            .withEnv("APP_DB_USER", APP_USER)
            .withEnv("APP_DB_PASSWORD", APP_PASSWORD)
            .withCopyFileToContainer(MountableFile.forHostPath("../infra/postgres/init/01-app-role.sh", 0755),
                    "/docker-entrypoint-initdb.d/01-app-role.sh");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", () -> APP_USER);
        registry.add("spring.datasource.password", () -> APP_PASSWORD);
        registry.add("spring.flyway.user", () -> OWNER);
        registry.add("spring.flyway.password", () -> OWNER_PASSWORD);
        registry.add("spring.flyway.placeholders.appDbUser", () -> APP_USER);
        registry.add("bhairavi.files.local-dir", () -> "target/test-files");
        registry.add("bhairavi.identity.jwt-secret", () -> "dGVzdC1vbmx5LWp3dC1zZWNyZXQtdGhhdC1pcy1sb25nLWVub3VnaC0xMjM0NTY=");
        registry.add("bhairavi.jobs.enabled", () -> "false"); // tests run jobs directly with a fixed date
        registry.add("bhairavi.pii.encryption-key", () -> "dGVzdC1vbmx5LXBpaS1rZXktMzItYnl0ZXMtbG9uZyE=");
        registry.add("bhairavi.identity.seed.name", () -> OWNER_NAME);
        registry.add("bhairavi.identity.seed.email", () -> OWNER_EMAIL);
        registry.add("bhairavi.identity.seed.mobile", () -> OWNER_MOBILE);
        registry.add("bhairavi.identity.seed.password", () -> OWNER_PASSWORD_LOGIN);
    }

    protected static Connection ownerConnection() throws SQLException {
        return DriverManager.getConnection(POSTGRES.getJdbcUrl(), OWNER, OWNER_PASSWORD);
    }
}
