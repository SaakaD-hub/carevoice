package com.carevoice.shared.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

import java.time.Clock;

/**
 * Shared wiring. {@code @EnableAsync} makes {@code @ApplicationModuleListener} handlers run on a
 * separate thread after the publishing transaction commits, so a slow or failing consumer never
 * blocks or rolls back the publisher. Spring Boot's default task executor runs them.
 */
@Configuration(proxyBeanMethods = false)
@EnableAsync
class SharedConfig {

    /**
     * One clock for the whole app. Domain code receives time from it (never Instant.now()),
     * so deadlines and escalation can be tested with a fixed or moving clock.
     */
    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
