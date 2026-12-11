package com.carevoice.shared.domain.exception;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DomainExceptionTest {

    @Test
    @DisplayName("a domain error carries a stable code and a message")
    void carriesCodeAndMessage() {
        DomainException ex = new DomainException("PLAN_LOCKED", "The plan is approved and read-only");
        assertThat(ex.code()).isEqualTo("PLAN_LOCKED");
        assertThat(ex.getMessage()).isEqualTo("The plan is approved and read-only");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"plan_locked", "Plan-Locked", "_PLAN", "PLAN_", "PLAN LOCKED"})
    @DisplayName("the code must be UPPER_SNAKE_CASE")
    void codeMustBeUpperSnakeCase(String code) {
        assertThatThrownBy(() -> new DomainException(code, "x")).isInstanceOf(IllegalArgumentException.class);
    }
}
