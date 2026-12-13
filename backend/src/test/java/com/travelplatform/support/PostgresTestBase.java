package com.travelplatform.support;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Base class for tests that need a real PostgreSQL database.
 *
 * <p>The test profile uses H2 with Flyway turned off, so it never runs the migrations. Tests that extend
 * this class instead run every Flyway migration on a fresh PostgreSQL 16 container and let Hibernate
 * validate all entities against the result ({@code ddl-auto: validate}). This is the D-13 check:
 * "a clean database built from the migrations alone matches the ER diagram".
 *
 * <p>One container is shared by all test classes of a run; Testcontainers removes it when the JVM exits.
 * Docker must be running.
 */
public abstract class PostgresTestBase {

    protected static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void postgresProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.jpa.properties.hibernate.dialect", () -> "org.hibernate.dialect.PostgreSQLDialect");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.flyway.baseline-on-migrate", () -> "false");
    }
}
