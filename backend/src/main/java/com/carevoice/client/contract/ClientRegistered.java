package com.carevoice.client.contract;

import com.carevoice.shared.domain.event.AuditableEvent;

import java.time.Instant;
import java.util.UUID;

/** A new client was registered. IDs only. */
public record ClientRegistered(UUID eventId, Instant occurredAt, UUID clientId) implements AuditableEvent {

    @Override
    public UUID subjectId() {
        return clientId;
    }
}
