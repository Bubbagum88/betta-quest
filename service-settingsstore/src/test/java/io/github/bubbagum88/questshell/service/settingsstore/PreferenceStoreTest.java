package io.github.bubbagum88.questshell.service.settingsstore;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.github.bubbagum88.questshell.core.services.Preferences;
import io.github.bubbagum88.questshell.core.services.Preferences.Result;
import io.github.bubbagum88.questshell.core.services.Preferences.Type;

public class PreferenceStoreTest {
    private final Map<String, String> props = new HashMap<>();
    private final PreferenceStore store = new PreferenceStore(props::get, 0);

    private static JSONObject schema(String pkg, String contents) throws Exception {
        return new JSONObject("{\"add\":true,\"restart\":false,\"schemas\":[{\"version\":\"1.0\",\"packageName\":\""
                + pkg + "\",\"contents\":[" + contents + "]}]}");
    }

    private void declareDefaults() throws Exception {
        store.apply(schema("com.example.owner",
                "{\"key\":\"volume\",\"type\":\"integer\",\"default\":\"7\",\"scope\":\"current_user\"},"
                        + "{\"key\":\"dnd\",\"type\":\"boolean\",\"default\":\"false\",\"scope\":\"system\",\"hasWritePermission\":true},"
                        + "{\"key\":\"ratio\",\"type\":\"double\",\"default\":\"1.5\",\"scope\":\"system\"},"
                        + "{\"key\":\"name\",\"type\":\"string\",\"default\":\"abc\",\"scope\":\"crossUser\"}"));
    }

    @Test public void undeclaredKeyIsUndefined() {
        assertNull(store.read("nope", Type.INTEGER, 0));
        assertEquals(Result.UNDEFINED, store.write("x", "nope", Type.INTEGER, "1", 0));
        assertEquals(Result.UNDEFINED, store.reset("x", "nope", 0));
    }

    @Test public void defaultsNormalizedAsStock() throws Exception {
        declareDefaults();
        assertEquals("7", store.read("volume", Type.INTEGER, 0));
        assertEquals("1.500000", store.read("ratio", Type.DOUBLE, 0));
        assertEquals("false", store.read("dnd", Type.BOOLEAN, 0));
        assertEquals("abc", store.read("name", Type.STRING, 0));
    }

    @Test public void strtolStyleDefault() {
        assertEquals("12", PrefKey.normalizeDefault(Type.INTEGER, "12abc"));
        assertEquals("0", PrefKey.normalizeDefault(Type.INTEGER, "abc"));
        assertEquals("-3", PrefKey.normalizeDefault(Type.LONG, " -3"));
        assertEquals("2.500000", PrefKey.normalizeDefault(Type.DOUBLE, "2.5x"));
    }

    @Test public void propertyOverridesDefault() throws Exception {
        props.put("persist.ovr.prefs_default.volume", "3");
        declareDefaults();
        assertEquals("3", store.read("volume", Type.INTEGER, 0));
    }

    @Test public void entryWithoutTypeOrDefaultSkipped() throws Exception {
        List<String> took = store.apply(schema("p",
                "{\"key\":\"a\",\"type\":\"integer\"},{\"key\":\"b\",\"default\":\"1\"},{\"type\":\"integer\",\"default\":\"1\"},"
                        + "{\"key\":\"c\",\"type\":\"integer\",\"default\":\"1\"}"));
        assertEquals(List.of("c"), took);
    }

    @Test public void writeRules() throws Exception {
        declareDefaults();
        assertEquals(Result.DENIED, store.write("com.other", "volume", Type.INTEGER, "5", 0));
        assertEquals(Result.OK, store.write("com.example.owner", "volume", Type.INTEGER, "5", 0));
        assertEquals(Result.OK, store.write("com.other", "dnd", Type.BOOLEAN, "true", 0));
        assertEquals(Result.OK, store.write("root", "volume", Type.INTEGER, "6", 0));
        assertEquals(Result.WRONG_TYPE, store.write("root", "volume", Type.STRING, "6", 0));
        assertEquals(Result.BAD_VALUE, store.write("root", "volume", Type.INTEGER, "six", 0));
        assertEquals(Result.BAD_VALUE, store.write("root", "dnd", Type.BOOLEAN, "yes", 0));
        assertEquals("6", store.read("volume", Type.INTEGER, 0));
        assertNull(store.read("volume", Type.STRING, 0));
    }

    @Test public void scopes() throws Exception {
        declareDefaults();
        store.write("root", "volume", Type.INTEGER, "9", 10);
        assertEquals("7", store.read("volume", Type.INTEGER, 0));
        assertEquals("9", store.read("volume", Type.INTEGER, 10));
        store.write("root", "dnd", Type.BOOLEAN, "true", 10);
        assertEquals("true", store.read("dnd", Type.BOOLEAN, 0));
        store.write("root", "volume", Type.INTEGER, "4", Preferences.CURRENT_USER);
        assertEquals("4", store.read("volume", Type.INTEGER, 0));
    }

    @Test public void resetReturnsDefault() throws Exception {
        declareDefaults();
        store.write("root", "volume", Type.INTEGER, "2", 0);
        assertEquals(Result.DENIED, store.reset("com.other", "volume", 0));
        assertEquals(Result.OK, store.reset("com.example.owner", "volume", 0));
        assertEquals("7", store.read("volume", Type.INTEGER, 0));
    }

    @Test public void listenersHearOnlyTheirKeys() throws Exception {
        declareDefaults();
        List<String> heard = new ArrayList<>();
        Preferences.Listener l = ks -> heard.add(ks[0]);
        store.listen(l, "dnd");
        store.write("root", "volume", Type.INTEGER, "1", 0);
        store.write("root", "dnd", Type.BOOLEAN, "true", 0);
        store.reset("root", "dnd", 0);
        store.unlisten(l);
        store.write("root", "dnd", Type.BOOLEAN, "true", 0);
        assertEquals(List.of("dnd", "dnd"), heard);
    }

    @Test public void ownershipKept() throws Exception {
        declareDefaults();
        store.write("root", "volume", Type.INTEGER, "2", 0);
        assertTrue(store.apply(schema("com.thief",
                "{\"key\":\"volume\",\"type\":\"string\",\"default\":\"x\",\"hasWritePermission\":true}")).isEmpty());
        assertEquals(Type.INTEGER, store.typeOf("volume"));
        assertEquals("2", store.read("volume", Type.INTEGER, 0));
        // The owner changing the type drops the value.
        store.apply(schema("com.example.owner", "{\"key\":\"volume\",\"type\":\"string\",\"default\":\"x\"}"));
        assertEquals("x", store.read("volume", Type.STRING, 0));
    }

    @Test public void removeDropsPackageKeys() throws Exception {
        declareDefaults();
        store.apply(new JSONObject("{\"add\":false,\"schemas\":[{\"packageName\":\"com.example.owner\"}]}"));
        assertNull(store.typeOf("volume"));
        assertTrue(store.declared().isEmpty());
    }

    @Test public void saveAndLoad() throws Exception {
        declareDefaults();
        store.write("root", "volume", Type.INTEGER, "3", 10);
        store.write("root", "dnd", Type.BOOLEAN, "true", 0);
        PreferenceStore again = new PreferenceStore(k -> null, 0);
        again.load(new JSONObject(store.toJson().toString()));
        assertEquals("3", again.read("volume", Type.INTEGER, 10));
        assertEquals("true", again.read("dnd", Type.BOOLEAN, 0));
        assertEquals("1.500000", again.read("ratio", Type.DOUBLE, 0));
        assertArrayEquals(new Object[] {"dnd", "name", "ratio", "volume"},
                again.declared().stream().map(k -> k.key).toArray());
    }

    @Test public void declareFromText() {
        assertEquals(1, store.declare("{\"schemas\":[{\"packageName\":\"p\",\"contents\":[{\"key\":\"k\",\"type\":\"boolean\",\"default\":\"false\"}]}]}"));
        assertEquals("false", store.read("k", Type.BOOLEAN, 0));
        assertEquals(0, store.declare("not json"));
    }
}
