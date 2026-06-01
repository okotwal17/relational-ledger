package com.relationalledger.ledger;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Base class for integration tests. Starts ONE disposable PostgreSQL container
 * for the whole test run and points every test's datasource at it.
 *
 * <p>This is the "singleton container" pattern: the container is a static field
 * started once in a static initializer, so it's shared across all test classes
 * (fast) and stays up for the entire JVM — Testcontainers' reaper cleans it up
 * when the JVM exits. {@code @DynamicPropertySource} overrides the app's
 * datasource settings with the container's, so tests never touch your dev DB.
 */
public abstract class AbstractIntegrationTest {

    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }
}
