package com.carevoice.staff.adapter.in.event;

import com.carevoice.client.contract.ClientCareEnded;
import com.carevoice.staff.application.service.StaffService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Releases a client's aide assignments when care ends.
 * <p>
 * {@code @ApplicationModuleListener}: runs asynchronously after the client module's transaction
 * committed, in its own new transaction, and is tracked in {@code event_publication}. If it throws,
 * the publication stays incomplete and is redelivered on restart. Idempotent: a redelivery finds
 * no assignment left and changes nothing. Logs IDs only.
 */
@Component
class ClientCareEndedListener {

    private static final Logger log = LoggerFactory.getLogger(ClientCareEndedListener.class);

    private final StaffService staff;

    ClientCareEndedListener(StaffService staff) {
        this.staff = staff;
    }

    @ApplicationModuleListener
    void on(ClientCareEnded event) {
        int released = staff.releaseClient(event.clientId(), event.occurredAt());
        log.info("client care ended: assignments released clientId={} eventId={} aidesChanged={}",
                event.clientId(), event.eventId(), released);
    }
}
