package io.github.bubbagum88.questshell.service.settingsstore;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CopyOnWriteArrayList;

import io.github.bubbagum88.questshell.core.services.Preferences;

/**
 * Betta's settings store with stock's preferences-service rules
 * (docs/SERVICE-SETTINGSSTORE.md): keys exist only once a package declares
 * them in a schema; each has a type, default, scope and owner; writes are
 * checked for the key, the type and the caller; reset returns the default;
 * listeners hear the keys that changed. Pure Java (org.json only); the
 * Android side persists {@link #toJson} and calls {@link #load}.
 */
public final class PreferenceStore implements Preferences {
    /** Reads a system property (stock's default overrides); null when unset. */
    public interface Props {
        String get(String name);
    }

    /** Called after any change, to save. */
    public interface OnDirty {
        void dirty();
    }

    /** Callers treated as the OS (stock's OS write permission): may write any key. */
    static final Set<String> OS_CALLERS = new HashSet<>(Arrays.asList("android", "root", "system"));
    static final String DEFAULT_PROP = "persist.ovr.prefs_default.";
    static final int SYSTEM_SLOT = -1;

    private final Props props;
    private final int currentUser;
    private OnDirty onDirty = () -> {};
    private final Map<String, PrefKey> keys = new TreeMap<>();
    /** user (or SYSTEM_SLOT) -> key -> text value. */
    private final Map<Integer, Map<String, String>> values = new TreeMap<>();
    private final CopyOnWriteArrayList<Watch> watches = new CopyOnWriteArrayList<>();

    private static final class Watch {
        final Listener listener;
        final String[] keys;

        Watch(Listener listener, String[] keys) {
            this.listener = listener;
            this.keys = keys;
        }
    }

    public PreferenceStore(Props props, int currentUser) {
        this.props = props;
        this.currentUser = currentUser;
    }

    public void setOnDirty(OnDirty d) { onDirty = d == null ? () -> {} : d; }

    // --- schemas --------------------------------------------------------

    /**
     * Applies a schema list in stock's format:
     * {@code {"add":true,"schemas":[{"packageName":..,"contents":[{"key","type","default",
     * "scope","hasWritePermission","isOwner"}]}]}}. Returns the keys taken
     * (an entry missing key, type or default is skipped, as stock does).
     * {@code "add": false} drops the listed packages' own keys.
     */
    public synchronized List<String> apply(JSONObject list) throws JSONException {
        List<String> taken = new ArrayList<>();
        boolean add = list.optBoolean("add", true);
        JSONArray schemas = list.getJSONArray("schemas");
        for (int i = 0; i < schemas.length(); i++) {
            JSONObject schema = schemas.getJSONObject(i);
            String pkg = schema.getString("packageName");
            if (!add) {
                dropPackage(pkg);
                continue;
            }
            JSONArray contents = schema.optJSONArray("contents");
            if (contents == null) continue;
            for (int j = 0; j < contents.length(); j++) {
                PrefKey k = parse(contents.getJSONObject(j), pkg);
                if (k != null && declare(k)) taken.add(k.key);
            }
        }
        if (!taken.isEmpty() || !add) onDirty.dirty();
        return taken;
    }

    @Override public int declare(String schemaListJson) {
        try {
            return apply(new JSONObject(schemaListJson)).size();
        } catch (JSONException e) {
            return 0;
        }
    }

    private PrefKey parse(JSONObject o, String pkg) {
        if (!o.has("key") || !o.has("default")) return null;
        Type type = PrefKey.type(o.optString("type", null));
        if (type == null) return null;
        String key = o.optString("key");
        String override = props.get(DEFAULT_PROP + key);
        String def = override != null && !override.isEmpty() ? override : o.optString("default");
        return new PrefKey(key, type, PrefKey.normalizeDefault(type, def),
                PrefKey.scope(o.optString("scope", "")), pkg,
                o.optBoolean("hasWritePermission", false));
    }

    /**
     * Declares a key. A key another package already owns stays as it is
     * (false). The owner declaring it again replaces its default, scope and
     * write rule; values are kept unless the type changed.
     */
    synchronized boolean declare(PrefKey k) {
        PrefKey old = keys.get(k.key);
        if (old != null && !old.owner.equals(k.owner)) return false;
        if (old != null && old.type != k.type) {
            for (Map<String, String> m : values.values()) m.remove(k.key);
        }
        keys.put(k.key, k);
        return true;
    }

    private void dropPackage(String pkg) {
        Iterator<Map.Entry<String, PrefKey>> it = keys.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, PrefKey> e = it.next();
            if (!e.getValue().owner.equals(pkg)) continue;
            for (Map<String, String> m : values.values()) m.remove(e.getKey());
            it.remove();
        }
    }

    // --- values ---------------------------------------------------------

    private int slot(PrefKey k, int user) {
        if (k.scope == PrefKey.Scope.SYSTEM) return SYSTEM_SLOT;
        return user == CURRENT_USER ? currentUser : user;
    }

    @Override public synchronized String read(String key, Type type, int user) {
        PrefKey k = keys.get(key);
        if (k == null || (type != null && k.type != type)) return null;
        Map<String, String> m = values.get(slot(k, user));
        String v = m == null ? null : m.get(key);
        return v != null ? v : k.defaultValue;
    }

    @Override public Result write(String caller, String key, Type type, String value, int user) {
        Result r;
        synchronized (this) {
            PrefKey k = keys.get(key);
            if (k == null) return Result.UNDEFINED;
            if (type != null && k.type != type) return Result.WRONG_TYPE;
            if (!mayWrite(caller, k)) return Result.DENIED;
            String v = PrefKey.normalizeValue(k.type, value);
            if (v == null) return Result.BAD_VALUE;
            values.computeIfAbsent(slot(k, user), u -> new TreeMap<>()).put(key, v);
            r = Result.OK;
        }
        onDirty.dirty();
        notifyChanged(key);
        return r;
    }

    @Override public Result reset(String caller, String key, int user) {
        synchronized (this) {
            PrefKey k = keys.get(key);
            if (k == null) return Result.UNDEFINED;
            if (!mayWrite(caller, k)) return Result.DENIED;
            Map<String, String> m = values.get(slot(k, user));
            if (m != null) m.remove(key);
        }
        onDirty.dirty();
        notifyChanged(key);
        return Result.OK;
    }

    private static boolean mayWrite(String caller, PrefKey k) {
        return k.writable || k.owner.equals(caller) || OS_CALLERS.contains(caller);
    }

    @Override public synchronized Type typeOf(String key) {
        PrefKey k = keys.get(key);
        return k == null ? null : k.type;
    }

    /** Declared keys, by name (for the dump). */
    public synchronized List<PrefKey> declared() { return new ArrayList<>(keys.values()); }

    // --- listeners ------------------------------------------------------

    @Override public void listen(Listener listener, String... ks) {
        watches.add(new Watch(listener, ks.clone()));
    }

    @Override public void unlisten(Listener listener) {
        for (Watch w : watches) if (w.listener == listener) watches.remove(w);
    }

    private void notifyChanged(String key) {
        for (Watch w : watches) {
            for (String k : w.keys) {
                if (k.equals(key)) {
                    w.listener.onChanged(new String[] {key});
                    break;
                }
            }
        }
    }

    // --- saving ---------------------------------------------------------

    public synchronized JSONObject toJson() throws JSONException {
        JSONObject root = new JSONObject();
        root.put("version", 1);
        JSONObject ks = new JSONObject();
        for (PrefKey k : keys.values()) {
            JSONObject o = new JSONObject();
            o.put("type", PrefKey.typeName(k.type));
            o.put("default", k.defaultValue);
            o.put("scope", PrefKey.scopeName(k.scope));
            o.put("owner", k.owner);
            o.put("hasWritePermission", k.writable);
            ks.put(k.key, o);
        }
        root.put("keys", ks);
        JSONObject vs = new JSONObject();
        for (Map.Entry<Integer, Map<String, String>> e : values.entrySet()) {
            if (e.getValue().isEmpty()) continue;
            vs.put(Integer.toString(e.getKey()), new JSONObject(e.getValue()));
        }
        root.put("values", vs);
        return root;
    }

    /** Replaces everything with a saved {@link #toJson}. Bad entries are skipped. */
    public synchronized void load(JSONObject root) throws JSONException {
        keys.clear();
        values.clear();
        JSONObject ks = root.optJSONObject("keys");
        if (ks != null) {
            for (Iterator<String> it = ks.keys(); it.hasNext(); ) {
                String name = it.next();
                JSONObject o = ks.getJSONObject(name);
                Type t = PrefKey.type(o.optString("type", null));
                if (t == null) continue;
                keys.put(name, new PrefKey(name, t, o.optString("default", ""),
                        PrefKey.scope(o.optString("scope", "")), o.optString("owner", ""),
                        o.optBoolean("hasWritePermission", false)));
            }
        }
        JSONObject vs = root.optJSONObject("values");
        if (vs != null) {
            for (Iterator<String> it = vs.keys(); it.hasNext(); ) {
                String user = it.next();
                int u;
                try { u = Integer.parseInt(user); } catch (NumberFormatException e) { continue; }
                JSONObject m = vs.getJSONObject(user);
                Map<String, String> into = new LinkedHashMap<>();
                for (Iterator<String> kit = m.keys(); kit.hasNext(); ) {
                    String key = kit.next();
                    if (keys.containsKey(key)) into.put(key, m.getString(key));
                }
                if (!into.isEmpty()) values.put(u, new TreeMap<>(into));
            }
        }
    }
}
