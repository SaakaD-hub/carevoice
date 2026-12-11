package com.carevoice.shared.application.exception;

/** Thrown by repositories when an optimistic-lock version check fails (HTTP 409). */
public class ConcurrentUpdateException extends RuntimeException {

    public ConcurrentUpdateException(String what, Object id) {
        super(what + " " + id + " was changed by someone else; reload and try again");
    }
}
