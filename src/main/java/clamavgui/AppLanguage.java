package clamavgui;

import java.util.Locale;

enum AppLanguage {
    ES("es", "Español", Locale.forLanguageTag("es")),
    EN("en", "English", Locale.ENGLISH),
    DE("de", "Deutsch", Locale.GERMAN),
    SR_LATN("sr-Latn", "Srpski", Locale.forLanguageTag("sr-Latn"));

    private final String tag;
    private final String nativeName;
    private final Locale locale;

    AppLanguage(String tag, String nativeName, Locale locale) {
        this.tag = tag;
        this.nativeName = nativeName;
        this.locale = locale;
    }

    String tag() {
        return tag;
    }

    String nativeName() {
        return nativeName;
    }

    Locale locale() {
        return locale;
    }

    static AppLanguage fromTag(String tag) {
        if (tag == null || tag.isBlank()) {
            return null;
        }
        for (AppLanguage language : values()) {
            if (language.tag.equals(tag)) {
                return language;
            }
        }
        return null;
    }

    String resourceSuffix() {
        return tag.replace('-', '_');
    }
}