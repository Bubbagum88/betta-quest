package io.github.bubbagum88.questshell.profile;

/**
 * The words and initial Betta's profile shows; kept apart from Android so
 * they can be tested ({@code ProfileTextTest}).
 */
final class ProfileText {
    private ProfileText() {}

    /** A sensible cap so one long paste can't fill the panel. */
    static final int MAX_NAME = 40;

    /** A stored name trimmed and length-capped; "" when null or blank. */
    static String normalize(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        if (s.length() > MAX_NAME) s = s.substring(0, MAX_NAME).trim();
        return s;
    }

    /** The name to show: the stored name, or {@code fallback} when none is set. */
    static String displayName(String stored, String fallback) {
        String s = normalize(stored);
        if (!s.isEmpty()) return s;
        String f = fallback == null ? "" : fallback.trim();
        return f.isEmpty() ? "You" : f;
    }

    /**
     * One uppercase character for the avatar: the first letter or digit of the
     * shown name, or {@code "?"} if it has none.
     */
    static String initial(String shownName) {
        if (shownName != null) {
            for (int i = 0; i < shownName.length(); i++) {
                char c = shownName.charAt(i);
                if (Character.isLetterOrDigit(c)) {
                    return String.valueOf(Character.toUpperCase(c));
                }
            }
        }
        return "?";
    }
}
