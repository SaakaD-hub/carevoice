package com.carevoice.client.domain.valueobject;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ContactInfoTest {

    @Test
    @DisplayName("contact info needs a phone or an email")
    void needsAChannel() {
        assertThatThrownBy(() -> new ContactInfo(null, " ")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ContactInfo("", null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("phones are normalised to digits, keeping a leading +")
    void phoneNormalised() {
        assertThat(new ContactInfo("(617) 555-0101", null).phone()).isEqualTo("6175550101");
        assertThat(new ContactInfo("+1 617 555 0101", null).phone()).isEqualTo("+16175550101");
    }

    @ParameterizedTest
    @ValueSource(strings = {"123", "555-0101", "1234567890123456"})
    @DisplayName("a phone must have 10 to 15 digits")
    void phoneLength(String phone) {
        assertThatThrownBy(() -> new ContactInfo(phone, null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("emails are validated and lower-cased")
    void email() {
        assertThat(new ContactInfo(null, " Tom@Example.COM ").email()).isEqualTo("tom@example.com");
        assertThatThrownBy(() -> new ContactInfo(null, "not-an-email")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("SMS is preferred when a phone is present")
    void prefersSms() {
        ContactInfo both = new ContactInfo("6175550101", "tom@example.com");
        assertThat(both.prefersSms()).isTrue();
        assertThat(both.preferredDestination()).isEqualTo("6175550101");
        ContactInfo emailOnly = new ContactInfo(null, "tom@example.com");
        assertThat(emailOnly.prefersSms()).isFalse();
        assertThat(emailOnly.preferredDestination()).isEqualTo("tom@example.com");
    }
}
