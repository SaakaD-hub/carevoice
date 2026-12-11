package com.carevoice.client.domain.valueobject;

import com.carevoice.shared.domain.model.Guard;

import java.util.regex.Pattern;

/** A US postal address. Immutable; to move a client, replace the whole address. */
public record Address(String street, String city, String state, String zip) {

    private static final Pattern ZIP = Pattern.compile("\\d{5}(-\\d{4})?");
    private static final Pattern STATE = Pattern.compile("[A-Z]{2}");

    public Address {
        street = Guard.maxLength(Guard.notBlank(street, "street"), 160, "street");
        city = Guard.maxLength(Guard.notBlank(city, "city"), 80, "city");
        state = Guard.notBlank(state, "state").toUpperCase();
        zip = Guard.notBlank(zip, "zip");
        if (!STATE.matcher(state).matches()) {
            throw new IllegalArgumentException("state must be a two-letter code");
        }
        if (!ZIP.matcher(zip).matches()) {
            throw new IllegalArgumentException("zip must be 5 digits or ZIP+4");
        }
    }

    public String formatted() {
        return street + ", " + city + ", " + state + " " + zip;
    }
}
