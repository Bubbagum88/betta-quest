package io.github.bubbagum88.questshell.core;

/**
 * The system languages Settings offers on LineageOS (spec 27's language
 * item), as BCP 47 tags. The root helper accepts only these, so no free text
 * reaches the framework call that changes the locale. Pure Java.
 */
public final class Locales {
    private Locales() {}

    /** {label, tag}, each label in its own language. */
    public static final String[][] ALL = {
            {"English (US)", "en-US"}, {"English (UK)", "en-GB"}, {"Deutsch", "de-DE"},
            {"Français", "fr-FR"}, {"Español", "es-ES"}, {"Italiano", "it-IT"},
            {"Português (Brasil)", "pt-BR"}, {"Nederlands", "nl-NL"}, {"Polski", "pl-PL"},
            {"Русский", "ru-RU"}, {"Svenska", "sv-SE"}, {"Türkçe", "tr-TR"},
            {"日本語", "ja-JP"}, {"한국어", "ko-KR"}, {"中文 (简体)", "zh-CN"}, {"中文 (繁體)", "zh-TW"},
    };

    public static boolean allowed(String tag) {
        for (String[] row : ALL) if (row[1].equals(tag)) return true;
        return false;
    }

    /** The tag as the "language-REGION" pair of a property such as {@code en-US} or {@code en_US}, or null. */
    public static String normalise(String value) {
        if (value == null) return null;
        String tag = value.trim().replace('_', '-');
        return allowed(tag) ? tag : null;
    }
}
