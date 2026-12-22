package io.github.bubbagum88.questshell.service.settingsstore;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Process;
import android.util.AtomicFile;
import android.util.Log;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;

import io.github.bubbagum88.questshell.core.services.Preferences;

/**
 * Starts Betta's settings store in the app's process (stream 5,
 * docs/SERVICE-SETTINGSSTORE.md): loads it from device-protected storage,
 * publishes it as {@link Preferences.Holder}, saves after each change, and
 * answers a root-only command broadcast that stands in for stock's
 * {@code oculuspreferences} tool. Log tag {@code BettaPrefs}.
 */
public final class SettingsStoreService {
    static final String TAG = "BettaPrefs";
    /** Root or system only: get, set, reset, dump or schema (see docs). */
    public static final String ACTION_COMMAND = "io.github.bubbagum88.betta.action.PREFS";
    static final String SENDER_PERMISSION = "android.permission.INTERNAL_SYSTEM_WINDOW";
    static final String FILE = "settingsstore.json";
    /** Saves are gathered for this long (ms) so a burst of writes is one save. */
    static final long SAVE_DELAY_MS = 500;

    private static SettingsStoreService instance;

    private final PreferenceStore store;
    private final AtomicFile file;
    private final Handler io;
    private final Runnable save = this::save;

    public static synchronized void start(Context context) {
        if (instance != null) return;
        instance = new SettingsStoreService(context.getApplicationContext());
    }

    private SettingsStoreService(Context context) {
        Context dp = context.createDeviceProtectedStorageContext();
        file = new AtomicFile(new File(dp.getFilesDir(), FILE));
        HandlerThread t = new HandlerThread("BettaPrefs", Process.THREAD_PRIORITY_BACKGROUND);
        t.start();
        io = new Handler(t.getLooper());
        int user = Process.myUid() / 100000; // UserHandle.PER_USER_RANGE
        store = new PreferenceStore(SettingsStoreService::systemProperty, user);
        load();
        store.setOnDirty(() -> {
            io.removeCallbacks(save);
            io.postDelayed(save, SAVE_DELAY_MS);
        });
        Preferences.Holder.set(store);
        context.registerReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) {
                String out = command(i);
                Log.i(TAG, out);
                setResultData(out);
            }
        }, new IntentFilter(ACTION_COMMAND), SENDER_PERMISSION, io);
        Log.i(TAG, "started: " + store.declared().size() + " keys, user " + user + ", file " + file.getBaseFile());
    }

    private void load() {
        if (!file.getBaseFile().exists()) return;
        try (FileInputStream in = file.openRead()) {
            byte[] b = new byte[(int) file.getBaseFile().length()];
            int n = 0, r;
            while (n < b.length && (r = in.read(b, n, b.length - n)) > 0) n += r;
            store.load(new JSONObject(new String(b, 0, n, StandardCharsets.UTF_8)));
        } catch (IOException | JSONException e) {
            // A broken file starts the store empty; keep the bad copy to look at.
            Log.e(TAG, "could not read " + file.getBaseFile() + ", starting empty", e);
            file.getBaseFile().renameTo(new File(file.getBaseFile().getPath() + ".bad"));
        }
    }

    private void save() {
        FileOutputStream out = null;
        try {
            byte[] b = store.toJson().toString(1).getBytes(StandardCharsets.UTF_8);
            out = file.startWrite();
            out.write(b);
            file.finishWrite(out);
        } catch (IOException | JSONException e) {
            if (out != null) file.failWrite(out);
            Log.e(TAG, "save failed", e);
        }
    }

    /** One command from the broadcast; the reply is logged and returned as result data. */
    String command(Intent i) {
        String cmd = i.getStringExtra("cmd");
        String key = i.getStringExtra("key");
        int user = i.getIntExtra("user", Preferences.CURRENT_USER);
        if (cmd == null) return "no cmd (get, set, reset, dump, schema)";
        switch (cmd) {
            case "get": {
                Preferences.Type t = store.typeOf(key);
                return t == null ? key + ": undefined" : key + " (" + PrefKey.typeName(t) + ") = " + store.read(key, t, user);
            }
            case "set": {
                Preferences.Type t = store.typeOf(key);
                Preferences.Result r = store.write("root", key, t, i.getStringExtra("value"), user);
                return "set " + key + ": " + r;
            }
            case "reset":
                return "reset " + key + ": " + store.reset("root", key, user);
            case "schema":
                try {
                    return "schema: took " + store.apply(new JSONObject(i.getStringExtra("json")));
                } catch (JSONException | NullPointerException e) {
                    return "schema: bad json: " + e.getMessage();
                }
            case "dump": {
                StringBuilder sb = new StringBuilder("dump:");
                for (PrefKey k : store.declared()) {
                    sb.append("\n  ").append(k.key).append(' ').append(PrefKey.typeName(k.type))
                            .append(' ').append(PrefKey.scopeName(k.scope)).append(" owner=").append(k.owner)
                            .append(k.writable ? " writable" : "").append(" default=").append(k.defaultValue)
                            .append(" value=").append(store.read(k.key, k.type, user));
                }
                return sb.toString();
            }
            default:
                return "unknown cmd " + cmd;
        }
    }

    /** android.os.SystemProperties.get, a hidden API reached by reflection; null on failure or unset. */
    static String systemProperty(String name) {
        try {
            Class<?> c = Class.forName("android.os.SystemProperties");
            Method get = c.getMethod("get", String.class);
            String v = (String) get.invoke(null, name);
            return v == null || v.isEmpty() ? null : v;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }
}
