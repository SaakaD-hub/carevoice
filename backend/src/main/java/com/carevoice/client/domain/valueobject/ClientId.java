package com.carevoice.client.domain.valueobject;

import com.carevoice.shared.domain.model.Guard;

import java.util.UUID;

public record ClientId(UUID value) {

    public ClientId {
        Guard.notNull(value, "client id");
    }

    public static ClientId newId() {
        return new ClientId(UUID.randomUUID());
    }

    public static ClientId of(UUID value) {
        return new ClientId(value);
    }

    @Override
    public String toString() {
        return value.toString();
    }
}
