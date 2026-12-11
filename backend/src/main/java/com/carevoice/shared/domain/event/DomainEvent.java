package com.carevoice.shared.domain.event;

import java.time.Instant;
import java.util.UUID;

/**
 * Something that happened in the domain that other parts of the system may react to.
 * Events are immutable records named in the past tense (VisitStructured, TaskResolved).
 * They carry IDs and plain values only, so they can later travel over a message broker unchanged.
 * <p>
 * {@link #eventId()} is unique per event and stable across redeliveries: consumers use it
 * (or a business key) to make their handlers idempotent. See docs/EVENT_RELIABILITY.md.
 */
public interface DomainEvent {

    UUID eventId();

    Instant occurredAt();

    default String eventType() {
        return getClass().getSimpleName();
    }
}
