package com.carevoice.client.domain.valueobject;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AddressTest {

    @ParameterizedTest
    @ValueSource(strings = {"01803", "01803-1234"})
    @DisplayName("a zip is 5 digits or ZIP+4")
    void validZip(String zip) {
        assertThat(new Address("12 Elm St", "Burlington", "MA", zip).zip()).isEqualTo(zip);
    }

    @ParameterizedTest
    @ValueSource(strings = {"1803", "018031", "01803-12", "ABCDE", "01803 1234"})
    @DisplayName("any other zip is rejected")
    void invalidZip(String zip) {
        assertThatThrownBy(() -> new Address("12 Elm St", "Burlington", "MA", zip))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("the state is a 2-letter code, normalised to upper case")
    void stateRules() {
        assertThat(new Address("12 Elm St", "Burlington", "ma", "01803").state()).isEqualTo("MA");
        assertThatThrownBy(() -> new Address("12 Elm St", "Burlington", "Mass", "01803"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Address("12 Elm St", "Burlington", "M1", "01803"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("street and city are required")
    void requiredParts() {
        assertThatThrownBy(() -> new Address(" ", "Burlington", "MA", "01803")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Address("12 Elm St", null, "MA", "01803")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("addresses are compared by value")
    void valueEquality() {
        assertThat(new Address("12 Elm St", "Burlington", "MA", "01803"))
                .isEqualTo(new Address("12 Elm St", "Burlington", "ma", "01803"));
    }
}
