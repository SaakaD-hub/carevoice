package com.carevoice.shared.adapter.in.web;

import com.carevoice.shared.application.exception.ConcurrentUpdateException;
import com.carevoice.shared.application.exception.NotFoundException;
import com.carevoice.shared.domain.exception.DomainException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;

/**
 * Turns domain and application errors into RFC 9457 problem responses:
 * a broken business rule is 422 with a stable {@code code}, a missing aggregate is 404,
 * bad input is 400, and a stale (optimistic-lock) update is 409.
 * Messages carry IDs only, never personal data.
 */
@RestControllerAdvice
class ApiExceptionHandler {

    private static final String PROBLEM_BASE = "https://carevoice.dev/problems/";

    @ExceptionHandler(DomainException.class)
    ProblemDetail onRuleViolation(DomainException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage());
        problem.setTitle("Business rule violated");
        problem.setType(URI.create(PROBLEM_BASE + ex.code().toLowerCase().replace('_', '-')));
        problem.setProperty("code", ex.code());
        return problem;
    }

    @ExceptionHandler(NotFoundException.class)
    ProblemDetail onNotFound(NotFoundException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
        problem.setTitle("Not found");
        problem.setProperty("code", "NOT_FOUND");
        return problem;
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail onBadInput(IllegalArgumentException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        problem.setTitle("Invalid request");
        problem.setProperty("code", "INVALID_REQUEST");
        return problem;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail onInvalidBody(MethodArgumentNotValidException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Request body failed validation");
        problem.setTitle("Invalid request");
        problem.setProperty("code", "INVALID_REQUEST");
        problem.setProperty("fields", ex.getBindingResult().getFieldErrors().stream()
                .map(e -> e.getField()).distinct().toList());
        return problem;
    }

    @ExceptionHandler({ConcurrentUpdateException.class, OptimisticLockingFailureException.class})
    ProblemDetail onConflict(RuntimeException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                ex instanceof ConcurrentUpdateException ? ex.getMessage() : "The record was changed by someone else; reload and try again");
        problem.setTitle("Changed by someone else");
        problem.setProperty("code", "CONCURRENT_UPDATE");
        return problem;
    }
}
