package com.carevoice.shared.domain.model;

import com.carevoice.shared.domain.event.DomainEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AggregateRootTest {

    record SomethingHappened(UUID eventId, Instant occurredAt) implements DomainEvent {
    }

    static final class Sample extends AggregateRoot<UUID> {
        private final UUID id = UUID.randomUUID();

        @Override
        public UUID id() {
            return id;
        }

        void doSomething(Instant at) {
            raise(new SomethingHappened(UUID.randomUUID(), at));
        }

        void raiseNull() {
            raise(null);
        }
    }

    private static final Instant T0 = Instant.parse("2026-01-05T10:00:00Z");

    @Test
    @DisplayName("events raised by behaviour are kept until pulled, then cleared")
    void pullReturnsAndClearsEvents() {
        Sample sample = new Sample();
        sample.doSomething(T0);
        sample.doSomething(T0);

        assertThat(sample.peekEvents()).hasSize(2);
        assertThat(sample.pullEvents()).hasSize(2).allMatch(e -> e instanceof SomethingHappened);
        assertThat(sample.pullEvents()).isEmpty();
    }

    @Test
    @DisplayName("pending events cannot be changed from outside")
    void eventViewsAreReadOnly() {
        Sample sample = new Sample();
        sample.doSomething(T0);

        assertThatThrownBy(() -> sample.peekEvents().clear()).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> sample.pullEvents().clear()).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    @DisplayName("a null event cannot be raised")
    void nullEventRejected() {
        assertThatThrownBy(() -> new Sample().raiseNull()).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("the event type defaults to the record name")
    void eventTypeIsSimpleName() {
        assertThat(new SomethingHappened(UUID.randomUUID(), T0).eventType()).isEqualTo("SomethingHappened");
    }
}
