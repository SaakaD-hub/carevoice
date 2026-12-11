package com.carevoice.staff.contract;

import java.util.Optional;
import java.util.UUID;

/** The staff module's published, read-only query API, used by visit and escalation. */
public interface StaffDirectory {

    /** True only if the aide is active and assigned to the client. */
    boolean canRecordVisit(UUID aideId, UUID clientId);

    boolean nurseExists(UUID nurseId);

    /** The next escalation level for a nurse; empty at the top of the chain. */
    Optional<UUID> supervisorOf(UUID nurseId);

    Optional<UUID> anyOnCallNurse();

    Optional<NurseContact> nurseContact(UUID nurseId);

    /** channel is "SMS" or "EMAIL". */
    record NurseContact(UUID nurseId, String channel, String destination) {
    }
}
