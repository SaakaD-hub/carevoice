package com.carevoice.staff.domain.valueobject;

import com.carevoice.shared.domain.model.Guard;

import java.util.UUID;

public record AideId(UUID value) {

    public AideId {
        Guard.notNull(value, "aide id");
    }

    public static AideId newId() {
        return new AideId(UUID.randomUUID());
    }

    public static AideId of(UUID value) {
        return new AideId(value);
    }

    @Override
    public String toString() {
        return value.toString();
    }
}
