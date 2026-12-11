package com.carevoice.shared.adapter.out.event;

import com.carevoice.shared.application.port.DomainEventPublisher;
import com.carevoice.shared.domain.event.DomainEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/**
 * Publishes domain events on Spring's event bus. With spring-modulith-starter-jdbc on the
 * classpath, every transactional listener (including {@code @ApplicationModuleListener}) gets a row
 * in {@code event_publication}, written in the caller's transaction. Rows that never complete are
 * republished on restart. To split a module into its own service, replace this class with an
 * outbox-to-broker publisher; the application and domain layers stay unchanged.
 */
@Component
class SpringDomainEventPublisher implements DomainEventPublisher {

    private final ApplicationEventPublisher publisher;

    SpringDomainEventPublisher(ApplicationEventPublisher publisher) {
        this.publisher = publisher;
    }

    @Override
    public void publish(DomainEvent event) {
        publisher.publishEvent(event);
    }
}
