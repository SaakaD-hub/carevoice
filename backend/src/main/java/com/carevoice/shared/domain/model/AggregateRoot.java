package com.carevoice.shared.domain.model;

import com.carevoice.shared.domain.event.DomainEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Base class for aggregate roots. An aggregate root is the only object in its cluster that the
 * outside world may hold or call. It records the domain events raised by its behaviour; the
 * application layer pulls them after saving and publishes them.
 */
public abstract class AggregateRoot<ID> {

    private final transient List<DomainEvent> pendingEvents = new ArrayList<>();

    public abstract ID id();

    protected final void raise(DomainEvent event) {
        pendingEvents.add(Guard.notNull(event, "event"));
    }

    /** Returns the events raised since the last call and clears them. */
    public final List<DomainEvent> pullEvents() {
        List<DomainEvent> copy = List.copyOf(pendingEvents);
        pendingEvents.clear();
        return copy;
    }

    /** Read-only view, mainly for tests. */
    public final List<DomainEvent> peekEvents() {
        return Collections.unmodifiableList(pendingEvents);
    }
}
