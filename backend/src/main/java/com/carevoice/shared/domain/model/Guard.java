package com.carevoice.shared.domain.model;

import com.carevoice.shared.domain.exception.DomainException;

import java.util.Collection;

/**
 * Small argument checks used by entities and value objects to protect their invariants.
 * Malformed input raises {@link IllegalArgumentException} (HTTP 400); a broken business rule
 * raises {@link DomainException} with a stable code (HTTP 422).
 */
public final class Guard {

    private Guard() {
    }

    public static <T> T notNull(T value, String name) {
        if (value == null) {
            throw new IllegalArgumentException(name + " is required");
        }
        return value;
    }

    public static String notBlank(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " is required");
        }
        return value.strip();
    }

    public static String maxLength(String value, int max, String name) {
        if (value != null && value.length() > max) {
            throw new IllegalArgumentException(name + " must be at most " + max + " characters");
        }
        return value;
    }

    public static <C extends Collection<?>> C notEmpty(C value, String name) {
        if (value == null || value.isEmpty()) {
            throw new IllegalArgumentException(name + " must not be empty");
        }
        return value;
    }

    public static void isTrue(boolean condition, String code, String message) {
        if (!condition) {
            throw new DomainException(code, message);
        }
    }
}
