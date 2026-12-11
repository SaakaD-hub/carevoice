package com.carevoice.staff.domain.valueobject;

import com.carevoice.shared.domain.model.Guard;

import java.util.UUID;

public record NurseId(UUID value) {

    public NurseId {
        Guard.notNull(value, "nurse id");
    }

    public static NurseId newId() {
        return new NurseId(UUID.randomUUID());
    }

    public static NurseId of(UUID value) {
        return new NurseId(value);
    }

    @Override
    public String toString() {
        return value.toString();
    }
}
