package io.github.bubbagum88.questshell.service.quicksettings;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.util.concurrent.CopyOnWriteArrayList;

import io.github.bubbagum88.questshell.core.services.Preferences;
import io.github.bubbagum88.questshell.core.services.QuickSettings;

/**
 * Betta's quick-settings state (stream 5, docs/SERVICE-QUICKSETTINGS.md).
 * Declares stock's keys in the settings store, applies mic mute to Android's
 * microphone as stock's mic service does, and follows media volume. Needs
 * the settings store started first; without it, it logs and stays off.
 * Log tag {@code BettaQs}.
 */
public final class QuickSettingsService implements QuickSettings {
    static final String TAG = "BettaQs";
    /** Android's (hidden) volume broadcast. */
    static final String VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION";
    /** Root or system only: logs the whole state. */
    public static final String ACTION_DUMP = "io.github.bubbagum88.betta.action.QS_DUMP";

    private static QuickSettingsService instance;

    private final Preferences prefs;
    private final AudioManager audio;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final CopyOnWriteArrayList<Runnable> listeners = new CopyOnWriteArrayList<>();

    public static synchronized void start(Context context) {
        if (instance != null) return;
        Preferences p = Preferences.Holder.get();
        if (p == null) {
            Log.w(TAG, "settings store not running; quick settings state off");
            return;
        }
        instance = new QuickSettingsService(context.getApplicationContext(), p);
    }

    private QuickSettingsService(Context context, Preferences prefs) {
        this.prefs = prefs;
        this.audio = context.getSystemService(AudioManager.class);
        int took = prefs.declare(QuickSettingsRules.schema());
        prefs.listen(keys -> main.post(() -> changed(keys)),
                QuickSettingsRules.MIC_MUTED, QuickSettingsRules.DND, QuickSettingsRules.HAND_TRACKING);
        IntentFilter volume = new IntentFilter(VOLUME_CHANGED);
        context.registerReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) { fire(); }
        }, volume, null, main);
        context.registerReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) { Log.i(TAG, "dump: " + state()); }
        }, new IntentFilter(ACTION_DUMP), "android.permission.INTERNAL_SYSTEM_WINDOW", main);
        applyMic();
        QuickSettings.Holder.set(this);
        Log.i(TAG, "started: declared " + took + " keys; " + state());
    }

    private void changed(String[] keys) {
        for (String k : keys) {
            Log.i(TAG, k + " = " + prefs.read(k, Preferences.Type.BOOLEAN, Preferences.CURRENT_USER));
            if (QuickSettingsRules.MIC_MUTED.equals(k)) applyMic();
        }
        fire();
    }

    /** Stock's mic service rule. The sleep half has no source on Lineage yet (docs). */
    private void applyMic() {
        boolean mute = QuickSettingsRules.micShouldMute(micMuted(), false);
        if (audio == null) return;
        try {
            audio.setMicrophoneMute(mute);
            Log.i(TAG, "microphone " + (mute ? "muted" : "on") + " (Android reports " + audio.isMicrophoneMute() + ")");
        } catch (SecurityException e) {
            Log.e(TAG, "can't set microphone mute", e);
        }
    }

    private boolean bool(String key) {
        return "true".equals(prefs.read(key, Preferences.Type.BOOLEAN, Preferences.CURRENT_USER));
    }

    private void set(String key, boolean on) {
        Preferences.Result r = prefs.write(QuickSettingsRules.OWNER, key, Preferences.Type.BOOLEAN,
                Boolean.toString(on), Preferences.CURRENT_USER);
        if (r != Preferences.Result.OK) Log.w(TAG, "set " + key + " " + on + ": " + r);
    }

    @Override public boolean micMuted() { return bool(QuickSettingsRules.MIC_MUTED); }
    @Override public void setMicMuted(boolean on) { set(QuickSettingsRules.MIC_MUTED, on); }

    @Override public boolean doNotDisturb() { return bool(QuickSettingsRules.DND); }

    @Override public void setDoNotDisturb(boolean on) {
        set(QuickSettingsRules.DND, on);
        if (!on) set(QuickSettingsRules.IMMERSIVE_DND, false);
    }

    @Override public boolean handTracking() { return bool(QuickSettingsRules.HAND_TRACKING); }
    @Override public void setHandTracking(boolean on) { set(QuickSettingsRules.HAND_TRACKING, on); }

    @Override public int volume() {
        if (audio == null) return 0;
        return QuickSettingsRules.toSlider(audio.getStreamVolume(AudioManager.STREAM_MUSIC),
                audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
    }

    @Override public void setVolume(int value255) {
        if (audio == null) return;
        int max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, QuickSettingsRules.fromSlider(value255, max), 0);
    }

    @Override public boolean controllerBatteryShown(boolean connected) {
        return QuickSettingsRules.controllerBatteryShown(connected, handTracking());
    }

    @Override public void watch(Runnable l) { listeners.addIfAbsent(l); }
    @Override public void unwatch(Runnable l) { listeners.remove(l); }

    private void fire() { for (Runnable l : listeners) l.run(); }

    private String state() {
        return "mic_muted=" + micMuted() + " do_not_disturb=" + doNotDisturb()
                + " immersive_do_not_disturb=" + bool(QuickSettingsRules.IMMERSIVE_DND)
                + " hand_tracking_enabled=" + handTracking() + " volume=" + volume() + "/255"
                + (audio == null ? "" : " (stream " + audio.getStreamVolume(AudioManager.STREAM_MUSIC)
                + "/" + audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC) + ", mic muted by Android "
                + audio.isMicrophoneMute() + ")");
    }
}
