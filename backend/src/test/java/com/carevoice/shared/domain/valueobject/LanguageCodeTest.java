package com.carevoice.shared.domain.valueobject;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LanguageCodeTest {

    @ParameterizedTest
    @ValueSource(strings = {"en", "es", "ht", "pt", "fr", "vi", "zh"})
    @DisplayName("en, es, ht, pt, fr, vi and zh are supported")
    void supportedLanguagesAreAccepted(String code) {
        assertThat(LanguageCode.of(code).code()).isEqualTo(code);
        assertThat(LanguageCode.isSupported(code)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"de", "ru", "english", "e"})
    @DisplayName("any other language is rejected")
    void otherLanguagesAreRejected(String code) {
        assertThatThrownBy(() -> LanguageCode.of(code))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Unsupported language");
        assertThat(LanguageCode.isSupported(code)).isFalse();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    @DisplayName("a language code is required")
    void blankIsRejected(String code) {
        assertThatThrownBy(() -> new LanguageCode(code)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("codes are normalised to trimmed lower case and compared by value")
    void normalisedAndValueEquality() {
        assertThat(LanguageCode.of(" ES ")).isEqualTo(LanguageCode.of("es"));
        assertThat(LanguageCode.of("ES").toString()).isEqualTo("es");
    }

    @Test
    @DisplayName("English is recognised and every language has a display name")
    void englishAndDisplayName() {
        assertThat(LanguageCode.ENGLISH.isEnglish()).isTrue();
        assertThat(LanguageCode.of("es").isEnglish()).isFalse();
        assertThat(LanguageCode.of("ht").displayName()).isEqualTo("Haitian Creole");
    }
}
