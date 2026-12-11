package com.carevoice.shared.domain.valueobject;

import com.carevoice.shared.domain.model.Guard;

import java.util.Map;

/**
 * A language CareVoice supports for transcripts and family updates (ISO 639-1 code).
 * <p>
 * Why it is in the shared kernel: client (preferred language, family contacts), staff (languages
 * an aide speaks), visit (spoken language) and family (message language) all need the same
 * definition of "supported", and no single module owns it.
 */
public record LanguageCode(String code) {

    private static final Map<String, String> SUPPORTED = Map.of(
            "en", "English",
            "es", "Spanish",
            "ht", "Haitian Creole",
            "pt", "Portuguese",
            "fr", "French",
            "vi", "Vietnamese",
            "zh", "Chinese");

    public static final LanguageCode ENGLISH = new LanguageCode("en");

    public LanguageCode {
        code = Guard.notBlank(code, "language code").toLowerCase();
        if (!SUPPORTED.containsKey(code)) {
            throw new IllegalArgumentException("Unsupported language: " + code);
        }
    }

    public static LanguageCode of(String code) {
        return new LanguageCode(code);
    }

    public static boolean isSupported(String code) {
        return code != null && SUPPORTED.containsKey(code.strip().toLowerCase());
    }

    public boolean isEnglish() {
        return "en".equals(code);
    }

    public String displayName() {
        return SUPPORTED.get(code);
    }

    @Override
    public String toString() {
        return code;
    }
}
