package com.carevoice.staff.application.dto;

import com.carevoice.shared.domain.valueobject.LanguageCode;
import com.carevoice.staff.domain.model.Aide;

import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** Read model for an aide. */
public record AideView(UUID id, String name, Set<String> languages, boolean active, Set<UUID> assignedClients,
                       int version) {

    public static AideView from(Aide a) {
        return new AideView(a.id().value(), a.name(),
                a.languages().stream().map(LanguageCode::code).collect(Collectors.toSet()),
                a.isActive(), a.assignedClients(), a.version());
    }
}
