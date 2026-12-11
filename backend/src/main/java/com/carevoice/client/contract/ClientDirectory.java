package com.carevoice.client.contract;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The client module's published query API. Other modules depend on this interface and its
 * records only, never on the client domain. As a microservice, this becomes a REST/gRPC client
 * with the same signature. Read-only.
 */
public interface ClientDirectory {

    Optional<ClientSnapshot> findClient(UUID clientId);

    /** Consented family contacts of an active client, with the channel and language to use. */
    List<UpdateRecipient> updateRecipients(UUID clientId);

    record ClientSnapshot(UUID clientId, String firstName, String preferredLanguage, boolean active,
                          UUID primaryNurseId) {
    }

    /** channel is "SMS" or "EMAIL". */
    record UpdateRecipient(UUID contactId, String name, String language, String channel, String destination) {
    }
}
