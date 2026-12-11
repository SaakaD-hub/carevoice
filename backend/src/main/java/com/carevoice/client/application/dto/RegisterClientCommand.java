package com.carevoice.client.application.dto;

import java.time.LocalDate;

/** Input for registering a client. Validated by the domain. */
public record RegisterClientCommand(String fullName, LocalDate dateOfBirth, String preferredLanguage,
                                    String street, String city, String state, String zip) {
}
