package com.carevoice.client.domain.valueobject;

import com.carevoice.shared.domain.model.Guard;

import java.util.UUID;

public record FamilyContactId(UUID value) {

    public FamilyContactId {
        Guard.notNull(value, "family contact id");
    }

    public static FamilyContactId newId() {
        return new FamilyContactId(UUID.randomUUID());
    }

    public static FamilyContactId of(UUID value) {
        return new FamilyContactId(value);
    }

    @Override
    public String toString() {
        return value.toString();
    }
}
