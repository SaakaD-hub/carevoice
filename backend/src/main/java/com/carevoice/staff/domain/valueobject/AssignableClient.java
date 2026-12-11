package com.carevoice.staff.domain.valueobject;

import com.carevoice.shared.domain.model.Guard;

import java.util.UUID;

/**
 * What the staff domain needs to know about a client before assigning it to an aide: its ID and
 * whether care is still active. Built by the application service from the client module's
 * contract, so the staff domain never depends on the client module.
 */
public record AssignableClient(UUID clientId, boolean active) {

    public AssignableClient {
        Guard.notNull(clientId, "client id");
    }
}
