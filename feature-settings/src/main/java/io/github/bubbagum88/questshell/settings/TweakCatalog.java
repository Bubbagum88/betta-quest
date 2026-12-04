package io.github.bubbagum88.questshell.settings;

import android.content.Context;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Reads QuestEnhancer's tweak catalog (assets/qe-tweaks.json) into {@link Tweak}s. */
final class TweakCatalog {
    private static final String TAG = "Betta/Tweaks";
    static final String FILE = "qe-tweaks.json";

    private TweakCatalog() {}

    /** The tweaks Settings shows; empty (and logged) if the file can't be read. */
    static List<Tweak> load(Context context) {
        List<Tweak> out = new ArrayList<>();
        try (InputStream in = context.getAssets().open(FILE)) {
            byte[] bytes = new byte[in.available()];
            int read = 0;
            while (read < bytes.length) {
                int n = in.read(bytes, read, bytes.length - read);
                if (n < 0) break;
                read += n;
            }
            JSONArray list = new JSONObject(new String(bytes, 0, read, StandardCharsets.UTF_8))
                    .getJSONArray("tweaks");
            for (int i = 0; i < list.length(); i++) {
                Tweak tweak = tweak(list.getJSONObject(i));
                if (!Tweak.SKIPPED.contains(tweak.id)) out.add(tweak);
            }
        } catch (IOException | JSONException e) {
            Log.w(TAG, "can't read " + FILE, e);
        }
        return out;
    }

    private static Tweak tweak(JSONObject o) throws JSONException {
        Tweak t = new Tweak();
        t.id = o.getString("id");
        t.name = o.getString("name");
        t.area = o.optString("area", "");
        t.summary = o.optString("summary", "");
        t.author = o.optString("author", "");
        t.licence = o.optString("licence", "");
        t.risk = o.optString("risk", "");
        t.check = o.optString("check", "");
        t.install = o.optString("install", "");
        t.after = o.optString("after", "");
        JSONArray controls = o.optJSONArray("controls");
        for (int i = 0; controls != null && i < controls.length(); i++) {
            JSONObject c = controls.getJSONObject(i);
            Tweak.Control control = new Tweak.Control();
            control.type = c.getString("type");
            control.label = c.optString("label", "");
            control.hint = c.optString("hint", "");
            control.on = c.optString("on", "");
            control.off = c.optString("off", "");
            control.run = c.optString("run", "");
            control.confirm = c.optString("confirm", "");
            control.confirmOn = c.optString("confirmOn", "");
            control.confirmOff = c.optString("confirmOff", "");
            control.preference = c.optString("preference", "");
            control.state = Tweak.pattern(c.optString("state", ""));
            JSONArray options = c.optJSONArray("options");
            for (int j = 0; options != null && j < options.length(); j++) {
                JSONObject opt = options.getJSONObject(j);
                control.options.add(new String[] {opt.getString("label"), opt.getString("value")});
            }
            t.controls.add(control);
        }
        return t;
    }
}
