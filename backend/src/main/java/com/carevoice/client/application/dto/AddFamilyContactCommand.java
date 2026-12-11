package com.carevoice.client.application.dto;

/** Input for adding a family contact. Validated by the domain. */
public record AddFamilyContactCommand(String name, String relationship, String language, String phone, String email) {
}
