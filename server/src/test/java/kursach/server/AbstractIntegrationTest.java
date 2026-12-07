package kursach.server;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

public abstract class AbstractIntegrationTest {
    protected static void database(DynamicPropertyRegistry registry, String name) {
        registry.add("spring.datasource.url", () ->
                "jdbc:h2:mem:" + name + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE");
    }

    @DynamicPropertySource
    static void registerTestProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.driver-class-name", () -> "org.h2.Driver");
        registry.add("spring.datasource.username", () -> "sa");
        registry.add("spring.datasource.password", () -> "");
        registry.add("spring.jpa.database-platform", () -> "org.hibernate.dialect.H2Dialect");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
        registry.add("spring.flyway.enabled", () -> "false");
        registry.add("token.secret", () -> "test-token-secret-value-32-characters-min");
        registry.add("app.admin.email", () -> "admin@test.local");
        registry.add("app.admin.password", () -> "test-admin-pass");
        registry.add("app.seed.enabled", () -> "false");
        registry.add("app.generator.initial-enabled", () -> "false");
        registry.add("app.ai.connect-timeout-ms", () -> "200");
        registry.add("app.ai.read-timeout-ms", () -> "200");
        registry.add("app.ai.max-retries", () -> "0");
    }
}
