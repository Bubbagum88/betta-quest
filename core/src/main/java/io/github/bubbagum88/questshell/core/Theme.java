package io.github.bubbagum88.questshell.core;

/**
 * A skin for Betta: colours, shapes, type and density, with no Android
 * dependency so it can be unit tested. A layout arranges the features; a
 * theme only says how they look. Features read these values and never
 * hard-code a colour.
 */
public final class Theme {
    public final String id;
    public final String name;

    // Colour roles (ARGB).
    public final int bg, surface, surfaceRaised, sidebar;
    public final int text, textMuted, accent, accentOn, danger;
    public final int dockBg, dockBorder, tileBg, focusRing, scrim;

    // Shape, in dp.
    public final int radiusPanel, radiusTile, radiusPill, strokeWidth;

    // Type, in sp. Sized for the lens (about 14 px per degree): keep body text 16 or more.
    public final int titleSp, bodySp, labelSp;

    // Density, in dp.
    public final int tileSize, gridGap, padding;

    // Feedback.
    public final float hoverScale;

    private Theme(Builder b) {
        id = b.id; name = b.name;
        bg = b.bg; surface = b.surface; surfaceRaised = b.surfaceRaised; sidebar = b.sidebar;
        text = b.text; textMuted = b.textMuted; accent = b.accent; accentOn = b.accentOn; danger = b.danger;
        dockBg = b.dockBg; dockBorder = b.dockBorder; tileBg = b.tileBg; focusRing = b.focusRing; scrim = b.scrim;
        radiusPanel = b.radiusPanel; radiusTile = b.radiusTile; radiusPill = b.radiusPill; strokeWidth = b.strokeWidth;
        titleSp = b.titleSp; bodySp = b.bodySp; labelSp = b.labelSp;
        tileSize = b.tileSize; gridGap = b.gridGap; padding = b.padding;
        hoverScale = b.hoverScale;
    }

    public static Builder builder(String id, String name) { return new Builder(id, name); }

    /** Fields default to sensible values so a theme only states what differs. */
    public static final class Builder {
        final String id, name;
        int bg = 0xFFF1F5F9, surface = 0xFFFFFFFF, surfaceRaised = 0xFFE2E8F0, sidebar = 0xFFE8EDF3;
        int text = 0xFF0F172A, textMuted = 0xFF64748B, accent = 0xFF2563EB, accentOn = 0xFFFFFFFF, danger = 0xFFDC2626;
        int dockBg = 0xD9F1F5F9, dockBorder = 0x26000000, tileBg = 0xFFE2E8F0, focusRing = 0xFF3B82F6, scrim = 0x99000000;
        int radiusPanel = 24, radiusTile = 20, radiusPill = 999, strokeWidth = 1;
        int titleSp = 22, bodySp = 16, labelSp = 14;
        int tileSize = 112, gridGap = 16, padding = 16;
        float hoverScale = 1.05f;

        Builder(String id, String name) { this.id = id; this.name = name; }
        public Builder colors(int bg, int surface, int surfaceRaised, int sidebar) {
            this.bg = bg; this.surface = surface; this.surfaceRaised = surfaceRaised; this.sidebar = sidebar; return this;
        }
        public Builder text(int text, int muted) { this.text = text; this.textMuted = muted; return this; }
        public Builder accent(int accent, int on) { this.accent = accent; this.accentOn = on; return this; }
        public Builder danger(int c) { this.danger = c; return this; }
        public Builder dock(int bg, int border) { this.dockBg = bg; this.dockBorder = border; return this; }
        public Builder tile(int bg) { this.tileBg = bg; return this; }
        public Builder focus(int c) { this.focusRing = c; return this; }
        public Builder shape(int panel, int tile) { this.radiusPanel = panel; this.radiusTile = tile; return this; }
        public Builder density(int tileSize, int gap, int padding) {
            this.tileSize = tileSize; this.gridGap = gap; this.padding = padding; return this;
        }
        public Theme build() { return new Theme(this); }
    }
}
