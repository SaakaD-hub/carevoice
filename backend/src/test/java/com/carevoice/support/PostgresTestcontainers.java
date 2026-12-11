package com.carevoice.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * An isolated, throwaway PostgreSQL 16 for integration tests. Spring Boot points the DataSource
 * at it ({@code @ServiceConnection}); Flyway then applies V1 onwards to the empty database.
 * Nothing touches the developer's or the Docker Compose database. Test data is synthetic.
 */
@TestConfiguration(proxyBeanMethods = false)
public class PostgresTestcontainers {

    @Bean
    @ServiceConnection
    PostgreSQLContainer<?> postgres() {
        return new PostgreSQLContainer<>(DockerImageName.parse("postgres:16-alpine"));
    }
}
