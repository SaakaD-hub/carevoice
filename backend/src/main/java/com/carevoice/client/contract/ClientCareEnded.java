package com.carevoice.client.contract;

import com.carevoice.shared.domain.event.AuditableEvent;

import java.time.Instant;
import java.util.UUID;

/**
 * Care ended for a client. Consumers stop work for the client; for example staff releases the
 * client's aide assignments. Delivered at least once, so handlers must be idempotent.
 */
public record ClientCareEnded(UUID eventId, Instant occurredAt, UUID clientId) implements AuditableEvent {

    @Override
    public UUID subjectId() {
        return clientId;
    }
}
