package com.carevoice.shared.domain.model;

import com.carevoice.shared.domain.exception.DomainException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GuardTest {

    @Test
    @DisplayName("a required value cannot be null")
    void notNull() {
        assertThat(Guard.notNull("x", "name")).isEqualTo("x");
        assertThatThrownBy(() -> Guard.notNull(null, "name"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("name is required");
    }

    @Test
    @DisplayName("a required text cannot be blank and is trimmed")
    void notBlank() {
        assertThat(Guard.notBlank("  Ada  ", "name")).isEqualTo("Ada");
        assertThatThrownBy(() -> Guard.notBlank("  ", "name")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Guard.notBlank(null, "name")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("a text longer than its maximum is rejected")
    void maxLength() {
        assertThat(Guard.maxLength("abc", 3, "name")).isEqualTo("abc");
        assertThat(Guard.maxLength(null, 3, "name")).isNull();
        assertThatThrownBy(() -> Guard.maxLength("abcd", 3, "name"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("name must be at most 3 characters");
    }

    @Test
    @DisplayName("a required collection cannot be empty")
    void notEmpty() {
        assertThat(Guard.notEmpty(List.of(1), "items")).containsExactly(1);
        assertThatThrownBy(() -> Guard.notEmpty(List.of(), "items")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Guard.notEmpty(null, "items")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("a broken business rule raises a DomainException with its code")
    void isTrue() {
        Guard.isTrue(true, "SOME_RULE", "fine");
        assertThatThrownBy(() -> Guard.isTrue(false, "SOME_RULE", "broken"))
                .isInstanceOf(DomainException.class)
                .hasMessage("broken")
                .extracting(e -> ((DomainException) e).code())
                .isEqualTo("SOME_RULE");
    }
}
