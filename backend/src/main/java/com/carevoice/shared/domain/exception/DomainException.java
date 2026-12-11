package com.carevoice.shared.domain.exception;

import java.util.regex.Pattern;

/**
 * Thrown when a command would break a business rule. The code is stable and machine-readable
 * (for example TASK_NOT_ACKNOWLEDGED) so clients and other services can react to it.
 * The API returns it as HTTP 422 with the code in the problem details.
 */
public class DomainException extends RuntimeException {

    private static final Pattern CODE = Pattern.compile("[A-Z][A-Z0-9]*(_[A-Z0-9]+)*");

    private final String code;

    public DomainException(String code, String message) {
        super(message);
        if (code == null || !CODE.matcher(code).matches()) {
            throw new IllegalArgumentException("Domain error code must be UPPER_SNAKE_CASE: " + code);
        }
        this.code = code;
    }

    public String code() {
        return code;
    }
}
