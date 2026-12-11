package com.carevoice.shared.domain.event;

import java.util.UUID;

/**
 * Marker for events that must appear in the audit log (for example ClientRegistered,
 * ClientCareEnded, TaskOpened, TaskEscalated). The audit log records the event type, the event ID
 * and {@link #subjectId()} only, never names or free text.
 */
public interface AuditableEvent extends DomainEvent {

    /** The ID of the aggregate the event is about. */
    UUID subjectId();
}
