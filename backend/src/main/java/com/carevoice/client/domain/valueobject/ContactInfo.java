package com.carevoice.client.domain.valueobject;

import java.util.regex.Pattern;

/**
 * How to reach a family contact. At least one of phone or email is required.
 * Phone numbers are normalised to 10 to 15 digits, with an optional leading +.
 */
public record ContactInfo(String phone, String email) {

    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Pattern PHONE = Pattern.compile("^\\+?\\d{10,15}$");

    public ContactInfo {
        phone = normalisePhone(phone);
        email = email == null || email.isBlank() ? null : email.strip().toLowerCase();
        if (phone == null && email == null) {
            throw new IllegalArgumentException("a phone number or an email address is required");
        }
        if (phone != null && !PHONE.matcher(phone).matches()) {
            throw new IllegalArgumentException("phone must have 10 to 15 digits");
        }
        if (email != null && !EMAIL.matcher(email).matches()) {
            throw new IllegalArgumentException("email address is not valid");
        }
    }

    /** SMS reaches people faster, so it wins when both are present. */
    public boolean prefersSms() {
        return phone != null;
    }

    public String preferredDestination() {
        return prefersSms() ? phone : email;
    }

    private static String normalisePhone(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.strip();
        String digits = trimmed.replaceAll("[^0-9]", "");
        return trimmed.startsWith("+") ? "+" + digits : digits;
    }
}
