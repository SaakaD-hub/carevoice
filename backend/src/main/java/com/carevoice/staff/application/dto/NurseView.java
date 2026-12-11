package com.carevoice.staff.application.dto;

import com.carevoice.staff.domain.model.Nurse;
import com.carevoice.staff.domain.valueobject.NurseId;

import java.util.UUID;

/** Read model for a nurse. */
public record NurseView(UUID id, String name, String phone, String email, UUID supervisorId, boolean onCall,
                        int version) {

    public static NurseView from(Nurse n) {
        return new NurseView(n.id().value(), n.name(), n.phone(), n.email(),
                n.supervisorId().map(NurseId::value).orElse(null), n.isOnCall(), n.version());
    }
}
