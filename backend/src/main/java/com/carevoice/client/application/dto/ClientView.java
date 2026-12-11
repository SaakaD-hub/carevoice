package com.carevoice.client.application.dto;

import com.carevoice.client.domain.model.Client;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Read model returned to the web layer. The domain object itself never leaves the module. */
public record ClientView(UUID id, String fullName, LocalDate dateOfBirth, String preferredLanguage,
                         String address, String status, UUID primaryNurseId, List<Contact> familyContacts,
                         int version) {

    public record Contact(UUID id, String name, String relationship, String language, String phone,
                          String email, boolean primary, boolean consented) {
    }

    public static ClientView from(Client c) {
        return new ClientView(c.id().value(), c.fullName(), c.dateOfBirth(), c.preferredLanguage().code(),
                c.address().formatted(), c.status().name(), c.primaryNurseId().orElse(null),
                c.contacts().stream().map(fc -> new Contact(fc.id().value(), fc.name(), fc.relationship(),
                        fc.language().code(), fc.contactInfo().phone(), fc.contactInfo().email(),
                        fc.isPrimary(), fc.hasConsented())).toList(),
                c.version());
    }
}
