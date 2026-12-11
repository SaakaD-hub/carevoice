package com.carevoice.staff.domain.repository;

import java.time.Instant;
import java.util.UUID;

/**
 * Staff's own record of clients whose care ended, learned from {@code ClientCareEnded}.
 * <p>
 * Why it exists: assignment checks the client through the client module's directory, but the
 * release of assignments happens asynchronously after care ends. Without a staff-side record, an
 * assignment that read "active" just before care ended could commit after the release ran and
 * leave an ended client assigned. Assignment and release therefore both
 * {@link #lockClient lock the client} first, and assignment also checks {@link #isCareEnded}.
 */
public interface CareEndedClients {

    /**
     * Serialises assignment and release for one client until the current transaction ends.
     * Must be called inside a transaction.
     */
    void lockClient(UUID clientId);

    boolean isCareEnded(UUID clientId);

    /** Idempotent: recording the same client again changes nothing. */
    void recordCareEnded(UUID clientId, Instant endedAt);
}
