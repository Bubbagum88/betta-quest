package io.github.bubbagum88.questshell.core;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Guardian's settings and its config-param commands, rewritten from the
 * line-by-line read of v50 libguardian.so (quest1-DECOMP
 * research/meta-os/guardian-rewrite/: s1 part00 rows 26-27, s2 part00 row
 * 22, s2 part01 row 64, s4 part00 rows 117-118). Behaviour only, our code.
 *
 * <p>Stored as {@code guardian_settings.json}:
 * {@code {"settings":{"version":6, ...}}} (read). Defaults stock keeps in
 * read-only constants are not printed by the decompile; those here are
 * marked as Betta's choice.
 */
public final class GuardianSettings {
    public static final int VERSION = 6;

    /** Config param ids (read; Meta's own names in comments for interop). */
    public static final int HMD_TRIGGER_DIST = 1;      // CONFIG_PARM_HMD_TRIGGER_DIST
    public static final int HAND_TRIGGER_DIST = 2;     // CONFIG_PARM_HAND_TRIGGER_DIST
    public static final int HMD_VELOCITY = 6;          // CONFIG_PARM_HDM_VELOCITY_TRIGGER
    public static final int HAND_VELOCITY = 7;         // CONFIG_PARM_HAND_VELOCITY_TRIGGER
    public static final int SETTINGS_CONFIG = 8;
    public static final int TRACKING_MODE = 10;        // CONFIG_PARM_3DOF_MODE
    public static final int SIMPLE_SETTING = 13;
    public static final int GLANCEABLE = 16;
    public static final int BOUNDARY_COLOR = 17;
    public static final int INTRUSION_DETECTION = 19;
    public static final int PASSTHROUGH_PERCENT = 20;  // CONFIG_PARM_REALITY_TUNER_VALUE; the shell uses it as 0/100

    /** Read: trigger distances are clamped to at most 1.0 m. */
    public static final float TRIGGER_MAX_M = 1.0f;

    public float hmdTriggerDistance = 0.5f;   // read
    public float handTriggerDistance = 0.5f;  // Betta's choice (stock default not printed)
    public float stationaryHmdTriggerDistance = 0.5f;   // Betta's choice
    public float stationaryHandTriggerDistance = 0.5f;  // Betta's choice
    public float hmdTriggerVelocity;          // 0 = speed term off (stock default not printed)
    public float handTriggerVelocity;         // read: clamped to [0, 1]
    public float simpleSetting = 0.5f;        // read
    public boolean threeDof, threeDofForced, glanceable, intrusionDetection, paused;
    public int boundaryColor;
    public int passthroughPercent;            // read: stored 0..255

    /** Apply one config param (read). Returns 0, or -1 for an unknown id or while Guardian is off. */
    public int setParam(int id, float v, boolean guardianDisabled) {
        if (guardianDisabled || Float.isNaN(v)) return -1;
        switch (id) {
            case HMD_TRIGGER_DIST: hmdTriggerDistance = clamp(v, 0f, TRIGGER_MAX_M); return 0;
            case HAND_TRIGGER_DIST: handTriggerDistance = clamp(v, 0f, TRIGGER_MAX_M); return 0;
            case HMD_VELOCITY: hmdTriggerVelocity = clamp(v, 0f, 1f); return 0;   // stock offset/limit not printed
            case HAND_VELOCITY: handTriggerVelocity = clamp(v, 0f, 1f); return 0;
            case TRACKING_MODE: threeDof = v != 0f; threeDofForced = v == 2f; return 0;
            case SIMPLE_SETTING: simpleSetting = clamp(v, 0f, 1f); return 0;
            case GLANCEABLE: glanceable = v != 0f; return 0;
            case BOUNDARY_COLOR: boundaryColor = (int) v; return 0;   // stock then shows the boundary for 1.0 s
            case INTRUSION_DETECTION: intrusionDetection = v != 0f; return 0;
            case PASSTHROUGH_PERCENT: passthroughPercent = (int) clamp(v, 0f, 255f); return 0;
            default: return -1;   // 8 needs stock's presets (not printed); 23, 26, 29 and unknown ids: -1 (read)
        }
    }

    /** Seconds stock shows the boundary after a colour change (read). */
    public static final float COLOR_PREVIEW_S = 1.0f;

    public String toJson() {
        return String.format(Locale.ROOT,
                "{\"settings\":{\"version\":%d,\"hmdTriggerDistance\":%s,\"handTriggerDistance\":%s,"
                        + "\"stationaryHmdTriggerDistance\":%s,\"stationaryHandTriggerDistance\":%s,"
                        + "\"hmdTriggerVelocity\":%s,\"handTriggerVelocity\":%s,\"was3dofForcedOn\":%b,"
                        + "\"simpleSetting\":%s,\"isGlanceableBoundariesOn\":%b,\"customizationBoundaryColor\":%d,"
                        + "\"isIntrusionDetectionEnabled\":%b,\"realityTunerValue\":%d,\"guardian_paused\":%b}}",
                VERSION, f(hmdTriggerDistance), f(handTriggerDistance), f(stationaryHmdTriggerDistance),
                f(stationaryHandTriggerDistance), f(hmdTriggerVelocity), f(handTriggerVelocity), threeDofForced,
                f(simpleSetting), glanceable, boundaryColor, intrusionDetection, passthroughPercent, paused);
    }

    /**
     * Reads a stored file. A missing or other-version file gives the
     * defaults (stock rejects records whose version is not 6). Values are
     * clamped as stock clamps them; a bool is true only when its text
     * starts with "t" (read).
     */
    public static GuardianSettings fromJson(String json) {
        GuardianSettings s = new GuardianSettings();
        if (json == null || !json.contains("\"settings\"")) return s;
        Float ver = num(json, "version");
        if (ver == null || ver.intValue() != VERSION) return s;
        Float v;
        if ((v = num(json, "hmdTriggerDistance")) != null) s.hmdTriggerDistance = clamp(v, 0f, TRIGGER_MAX_M);
        if ((v = num(json, "handTriggerDistance")) != null) s.handTriggerDistance = clamp(v, 0f, TRIGGER_MAX_M);
        if ((v = num(json, "stationaryHmdTriggerDistance")) != null) s.stationaryHmdTriggerDistance = clamp(v, 0f, TRIGGER_MAX_M);
        if ((v = num(json, "stationaryHandTriggerDistance")) != null) s.stationaryHandTriggerDistance = clamp(v, 0f, TRIGGER_MAX_M);
        if ((v = num(json, "hmdTriggerVelocity")) != null) s.hmdTriggerVelocity = clamp(v, 0f, 1f);
        if ((v = num(json, "handTriggerVelocity")) != null) s.handTriggerVelocity = clamp(v, 0f, 1f);
        if ((v = num(json, "simpleSetting")) != null) s.simpleSetting = clamp(v, 0f, 1f);
        if ((v = num(json, "customizationBoundaryColor")) != null) s.boundaryColor = v.intValue();
        if ((v = num(json, "realityTunerValue")) != null) s.passthroughPercent = (int) clamp(v, 0f, 255f);
        s.threeDofForced = bool(json, "was3dofForcedOn");
        s.glanceable = bool(json, "isGlanceableBoundariesOn");
        s.intrusionDetection = bool(json, "isIntrusionDetectionEnabled");
        s.paused = bool(json, "guardian_paused");
        return s;
    }

    private static float clamp(float v, float lo, float hi) { return Math.max(lo, Math.min(hi, v)); }

    private static String f(float v) { return String.format(Locale.ROOT, "%.4f", v); }

    private static Float num(String json, String key) {
        Matcher m = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*(-?[0-9.eE+-]+)").matcher(json);
        if (!m.find()) return null;
        try { float v = Float.parseFloat(m.group(1)); return Float.isNaN(v) ? null : v; }
        catch (NumberFormatException e) { return null; }
    }

    private static boolean bool(String json, String key) {
        Matcher m = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*\"?([A-Za-z0-9]+)").matcher(json);
        return m.find() && m.group(1).startsWith("t");
    }
}
