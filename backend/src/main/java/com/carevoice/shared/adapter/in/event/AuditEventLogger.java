package com.carevoice.shared.adapter.in.event;

import com.carevoice.shared.domain.event.AuditableEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Development-level audit log: every committed auditable event becomes one structured log line
 * (shipped to Splunk). Only the event type and IDs are logged. Runs after commit, through the event
 * publication registry, so a line is not lost if the app stops before writing it. A redelivery
 * writes the same line again with the same eventId, so duplicates are recognisable.
 * <p>
 * This is NOT a healthcare compliance audit system: it does not record who acted, does not log
 * reads, is not tamper-evident storage and has no retention policy of its own.
 * See docs/ARCHITECTURE.md, "Audit logging: development level only".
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
