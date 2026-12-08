package com.omiranimsath.lootdrop.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * A real PostgreSQL for tests, started in Docker by Testcontainers and thrown away afterwards.
 * It is the same image as compose.yaml, so tests run the real Flyway migrations on the real
 * database instead of an in-memory imitation.
 *
 * <p>{@code @ServiceConnection} gives Spring the container's URL, user and password, so no
 * datasource properties are needed. Import this into any test that starts the database layer.
 * Spring reuses one application context, and so one container, for every test class with the
 * same configuration.
 */
@TestConfiguration(proxyBeanMethods = false)
public class PostgresTestConfiguration {

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
        return new PostgreSQLContainer("postgres:18-alpine");
    }
}
