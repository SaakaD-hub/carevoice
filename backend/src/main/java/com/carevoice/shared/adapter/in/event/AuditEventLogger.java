package com.carevoice.shared.adapter.in.event;

import com.carevoice.shared.domain.event.AuditableEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Audit trail: every committed auditable event becomes one structured log line (shipped to Splunk).
 * Only the event type and IDs are logged. Runs after commit, through the event publication
 * registry, so an audit line is not lost if the app stops before writing it. A redelivery
 * writes the same line again with the same eventId, so duplicates are recognisable.
 */
@Component
class AuditEventLogger {

    private static final Logger audit = LoggerFactory.getLogger("carevoice.audit");

    @ApplicationModuleListener
    void on(AuditableEvent event) {
        audit.info("audit type={} eventId={} subjectId={} occurredAt={}",
                event.eventType(), event.eventId(), event.subjectId(), event.occurredAt());
    }
}
