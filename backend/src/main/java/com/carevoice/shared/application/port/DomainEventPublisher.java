package com.carevoice.shared.application.port;

import com.carevoice.shared.domain.event.DomainEvent;

import java.util.List;

/**
 * Outbound port for publishing domain events. Application services call it after saving, inside
 * the same transaction, so the event and the state change commit (or roll back) together.
 * <p>
 * In the monolith it is backed by Spring's event bus plus the Spring Modulith JDBC event
 * publication registry: each listener's publication is stored in {@code event_publication} in the
 * publishing transaction and marked complete when the listener succeeds. Delivery is
 * at-least-once, never exactly-once, so every consumer must be idempotent.
 * See docs/EVENT_RELIABILITY.md.
 */
public interface DomainEventPublisher {

    void publish(DomainEvent event);

    default void publishAll(List<? extends DomainEvent> events) {
        events.forEach(this::publish);
    }
}
