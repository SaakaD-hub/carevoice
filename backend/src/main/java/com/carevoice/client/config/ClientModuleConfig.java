package com.carevoice.client.config;

import com.carevoice.client.application.service.ClientService;
import com.carevoice.client.domain.repository.ClientRepository;
import com.carevoice.shared.application.port.DomainEventPublisher;
import com.carevoice.shared.application.port.TransactionRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * Wires the client module. The application service is plain Java; Spring only assembles it.
 * The same bean is the module's published ClientDirectory.
 */
@Configuration(proxyBeanMethods = false)
class ClientModuleConfig {

    @Bean
    ClientService clientService(ClientRepository repository, DomainEventPublisher events,
                                TransactionRunner tx, Clock clock) {
        return new ClientService(repository, events, tx, clock);
    }
}
