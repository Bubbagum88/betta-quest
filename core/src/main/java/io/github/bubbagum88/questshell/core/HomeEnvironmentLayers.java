package io.github.bubbagum88.questshell.core;

/**
 * How the home's environment is chosen and blended each frame, rewritten
 * from the line-by-line read of VrShell's environment manager (v50
 * libshell.so 455911078; quest1-DECOMP research/meta-os/guardian-rewrite/
 * checklist-s7-libshell-env.md rows 1, 128-139, 158-159; s6 part03 row 22).
 * Behaviour only, our own code. Pure logic ({@code HomeEnvironmentLayersTest}).
 *
 * <p>Read rules:
 * <ul>
 *   <li>Selected = {@code environment_selected}. Empty or the word
 *       {@code default} means the default: {@code environment_default} when
 *       it names something, else the built-in fallback (the dome on Quest 1).
 *   <li>A resolved URI ending in an image ({@code .ktx}, {@code .jpg},
 *       {@code .png}) goes to the background (equirect) slot; anything else
 *       to the scene slot.
 *   <li>Layers are merged in a fixed order each frame; the first layer that
 *       sets a field wins it (first-wins is INFERRED from the order).
 *   <li>The Guardian layer replaces the home while a Guardian environment
 *       exists, passthrough is below 100% and Guardian setup is not drawing
 *       its own scene.
 *   <li>dt is clamped to 1/30 s. Modulate moves toward its target at
 *       speed x dt; a speed of 0 or less jumps. DIM is 0.05; the
 *       visibility "dim" default is 0.2.
 * </ul>
 */
public final class HomeEnvironmentLayers {
    private HomeEnvironmentLayers() {}

    public static final String DEFAULT_WORD = "default";
    public static final float MAX_DT_S = 1f / 30f;
    public static final float DIM = 0.05f;
    public static final float VISIBILITY_DIM = 0.2f;

    /** Where a resolved environment is drawn. */
    public enum Slot { SCENE, BACKGROUND }

    /** Selected, else default, else fallback (read). Never null when fallback is not. */
    public static String resolve(String selected, String defaultValue, String fallback) {
        String s = selected == null ? "" : selected.trim();
        if (!s.isEmpty() && !s.equals(DEFAULT_WORD)) return s;
        String d = defaultValue == null ? "" : defaultValue.trim();
        if (!d.isEmpty() && !d.equals(DEFAULT_WORD)) return d;
        return fallback;
    }

    /** True when stock would write the default back into an empty selected (read). */
    public static boolean fillsSelected(String selected) {
        return selected == null || selected.trim().isEmpty();
    }

    /** The slot for a resolved URI (read: image extensions go to the background). */
    public static Slot slotFor(String uri) {
        if (uri == null) return Slot.SCENE;
        String u = uri.toLowerCase(java.util.Locale.ROOT);
        int q = u.indexOf('?');
        if (q >= 0) u = u.substring(0, q);
        return u.endsWith(".ktx") || u.endsWith(".jpg") || u.endsWith(".png") ? Slot.BACKGROUND : Slot.SCENE;
    }

    /** One layer's settings; null fields are not set by that layer. */
    public static final class Layer {
        public String scene, background, sound;
        public Float soundVolume, modulate;
        public Boolean visible;

        public Layer scene(String s) { scene = s; return this; }
        public Layer background(String s) { background = s; return this; }
        public Layer sound(String s, float volume) { sound = s; soundVolume = volume; return this; }
        public Layer modulate(float m) { modulate = m; return this; }
        public Layer visible(boolean v) { visible = v; return this; }
    }

    /** The layer order (read): earlier wins. */
    public enum Order { GUARDIAN_SOUND, GUARDIAN, DISABLED, APP_OVERRIDE, SELECTED, SOUND_SLOT, BASE }

    /** Merges layers given in {@link Order} order (null entries skipped); first set wins. */
    public static Layer merge(Layer... inOrder) {
        Layer out = new Layer();
        for (Layer l : inOrder) {
            if (l == null) continue;
            if (out.scene == null) out.scene = l.scene;
            if (out.background == null) out.background = l.background;
            if (out.sound == null && l.sound != null) { out.sound = l.sound; out.soundVolume = l.soundVolume; }
            if (out.modulate == null) out.modulate = l.modulate;
            if (out.visible == null) out.visible = l.visible;
        }
        if (out.soundVolume == null) out.soundVolume = 1f;
        if (out.modulate == null) out.modulate = 1f;
        if (out.visible == null) out.visible = true;
        return out;
    }

    /** Whether the Guardian layer replaces the home this frame (read). */
    public static boolean guardianOverride(boolean guardianEnvExists, int passthroughPercent, boolean setupDrawsOwnScene) {
        return guardianEnvExists && passthroughPercent < 100 && !setupDrawsOwnScene;
    }

    /** One modulate step toward target (read: speed x clamped dt; speed <= 0 jumps). */
    public static float stepModulate(float current, float target, float speed, float dtS) {
        if (speed <= 0f) return target;
        float dt = Math.max(0f, Math.min(MAX_DT_S, dtS));
        float step = speed * dt;
        if (Math.abs(target - current) <= step) return target;
        return current + Math.signum(target - current) * step;
    }

    /**
     * Two background slots (read): the shown one stays until the loading one
     * reports loaded; a failed load keeps the shown one.
     */
    public static final class Backgrounds {
        private String shown, loading;

        public String shown() { return shown; }
        public String loading() { return loading; }

        /** Asks for a new background; the current one stays up meanwhile. */
        public void request(String uri) {
            if (uri == null ? shown == null : uri.equals(shown)) { loading = null; return; }
            loading = uri;
        }

        /** The loading background finished: it becomes the shown one. */
        public void loaded(String uri) {
            if (uri != null && uri.equals(loading)) { shown = uri; loading = null; }
        }

        /** The loading background failed: keep showing the old one. */
        public void failed(String uri) {
            if (uri != null && uri.equals(loading)) loading = null;
        }
    }
}
