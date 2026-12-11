package com.carevoice.shared.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration(proxyBeanMethods = false)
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
