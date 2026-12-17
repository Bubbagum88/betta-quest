package io.github.bubbagum88.questshell.settings;

/**
 * Betta's own one-character glyph for each Settings category tile (stock
 * shows an icon on each tile; these are plain Unicode symbols, not Meta's
 * art). An unknown id gets a dot.
 */
final class CategoryGlyphs {
    private CategoryGlyphs() {}

    static String of(String categoryId) {
        if (categoryId == null) return "\u2022";
        switch (categoryId) {
            case "system": return "\u2699";
            case "network": return "\u2248";
            case "guardian": return "\u25C8";
            case "personalization": return "\u2605";
            case "storage": return "\u25A4";
            case "apps": return "\u25A6";
            case "notifications": return "\u266A";
            case "devices": return "\u25A3";
            case "accessibility": return "\u263A";
            case "privacy": return "\u26BF";
            default: return "\u2022";
        }
    }
}
