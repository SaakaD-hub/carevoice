package com.carevoice.shared.application.exception;

/** Thrown by application services when a requested aggregate does not exist (HTTP 404). */
public class NotFoundException extends RuntimeException {

    public NotFoundException(String what, Object id) {
        super(what + " " + id + " was not found");
    }
}
