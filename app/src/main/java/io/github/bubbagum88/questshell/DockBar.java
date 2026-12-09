package io.github.bubbagum88.questshell;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import io.github.bubbagum88.questshell.core.AppEntry;
import io.github.bubbagum88.questshell.core.ForegroundApp;
import io.github.bubbagum88.questshell.core.ShellFeature;
import io.github.bubbagum88.questshell.core.ShellHost;
import io.github.bubbagum88.questshell.core.Tiles;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Compact single-row dock panel that opens other screens as separate panels.
 */
final class DockBar implements ShellFeature {
    private ShellHost host;
    private LinearLayout tiles;
    private static final String TAG = "Betta/DockBar";

    private static final class RunningApp {
        final String packageName;
        final String state;
        final List<Integer> panelIds;


        RunningApp(String packageName, String state, List<Integer> panelIds) {
            this.packageName = packageName;
            this.state = state;
            this.panelIds = panelIds;
        }

        boolean isImmersive() {
            return "Immersive".equals(state);
        }

        boolean isBackground() {
            return "Background".equals(state);
        }
    }

    private List<AppEntry> apps = Collections.emptyList();
    private final Map<String, RunningApp> running = new HashMap<>();
    private String lastStatusJson;
    private final Map<String, RunningApp> panelApps = new HashMap<>();
    private String foregroundVrPkg;
    private Runnable activityWatch;
    private boolean otherPanelActive;

    @Override
    public String title() {
        return "";
    }

    @Override
    public boolean fillsSpace() {
        return true;
    }

    @Override
    public View createView(ShellHost host, ViewGroup parent) {
        this.host = host;
        parent.setPadding(0, 0, 0, 0);
        Context context = parent.getContext();

        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        row.addView(navButton(context, "Profile", "systemux://profile"));
        row.addView(navButton(context, "Notifs", "systemux://notifications"));
        row.addView(navButton(context, "Quick", "systemux://quick_settings"));
        row.addView(navButton(context, "Settings", "systemux://settings"));

        tiles = new LinearLayout(context);
        tiles.setOrientation(LinearLayout.HORIZONTAL);
        tiles.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(tiles);

        row.addView(navButton(context, "Library", "systemux://library"));

        HorizontalScrollView scroll = new HorizontalScrollView(context);
        scroll.addView(row);
        return scroll;
    }

    @Override
    public void onShow() {
        if (activityWatch == null) {
            activityWatch = ForegroundApp.watch(this::refreshForeground);
        }
        updateForegroundPackage();
        rebuildTiles();
    }

    @Override
    public void onHide() {
        if (activityWatch != null) {
            activityWatch.run();
            activityWatch = null;
        }
    }

    @Override
    public void onAppsChanged(List<AppEntry> apps) {
        this.apps = apps;
        updateForegroundPackage();
        rebuildTiles();
    }

    @Override
    public void onCommand(String command) {
        if ("barVisibility 1".equals(command)) {
            refreshForeground();
            return;
        }

        if (!command.startsWith("appStatus ")) return;
        String json = command.substring("appStatus ".length());
        if (json.equals(lastStatusJson)) return;

        Map<String, RunningApp> next = new HashMap<>();
        boolean anotherActive = false;
        try {
            JSONObject root = new JSONObject(json);
            JSONArray appState = root.optJSONArray("appState");
            if (appState != null) {
                for (int i = 0; i < appState.length(); i++) {
                    JSONObject app = appState.optJSONObject(i);
                    if (app == null) continue;
                    String name = app.optString("name", "");
                    int slash = name.indexOf('/');
                    String pkg = slash > 0 ? name.substring(0, slash) : name;
                    String topState = app.optString("state", "");
                    List<Integer> panelIds = new ArrayList<>();
                    JSONArray panels = app.optJSONArray("panels");
                    if (panels != null) {
                        for (int j = 0; j < panels.length(); j++) {
                            JSONObject panel = panels.optJSONObject(j);
                            if (panel == null) continue;
                            String pState = panel.optString("state", "");
                            if (("Focused".equals(pState) || "Foreground".equals(pState))
                                    && !name.endsWith("AnytimeUIAndroidPanelService")
                                    && !name.endsWith("DestinationUiPanelService")) {
                                anotherActive = true;
                            }
                            int id = panel.optInt("panelId", -1);
                            if (id >= 0) panelIds.add(id);
                            if (topState.isEmpty()) topState = panel.optString("state", "");
                        }
                    }
                    if (!pkg.isEmpty()) {
                        next.put(pkg, new RunningApp(pkg, topState, panelIds));
                    }
                }
            }
        } catch (JSONException e) {
            Log.w(TAG, "bad appStatus: " + json, e);
            return;
        }

        lastStatusJson = json;
        panelApps.clear();
        panelApps.putAll(next);
        otherPanelActive = anotherActive;
        updateForegroundPackage();
        rebuildTiles();
    }

    private void refreshForeground() {
        if (updateForegroundPackage()) rebuildTiles();
    }

    private boolean updateForegroundPackage() {
        if (host == null) return false;
        String foregroundApp = ForegroundApp.current(host.context());
        String self = host.context().getPackageName();
        // 2D VrDesktop apps already appear in appStatus with panelIds; anything else non-shell is an immersive VR app.
        String next = (foregroundApp != null && !foregroundApp.equals(self)
                && !"com.oculus.vrshell".equals(foregroundApp)
                && !"com.oculus.shellenv".equals(foregroundApp)
                && !panelApps.containsKey(foregroundApp)) ? foregroundApp : null;
        if (Objects.equals(next, foregroundVrPkg)) return false;
        foregroundVrPkg = next;
        return true;
    }

    private RunningApp runningState(String pkg) {
        RunningApp panel = panelApps.get(pkg);
        if (panel != null) return panel;
        if (pkg.equals(foregroundVrPkg)) {
            return new RunningApp(pkg, otherPanelActive ? "Background" : "Immersive", Collections.emptyList());
        }
        return null;
    }

    private void rebuildTiles() {
        if (tiles == null || host == null) return;
        tiles.removeAllViews();
        Map<String, AppEntry> byPkg = new HashMap<>();
        Set<String> visible = new HashSet<>();
        for (AppEntry app : apps) {
            byPkg.put(app.packageName, app);
            if (!app.hidden) visible.add(app.packageName);
        }
        Set<String> added = new HashSet<>();
        List<String> pins = host.pins().list();
        for (String pkg : pins) {
            if (added.add(pkg)) addTile(byPkg.get(pkg));
        }
        for (String pkg : host.recents().visible(pins, visible)) {
            if (added.add(pkg)) addTile(byPkg.get(pkg));
        }
        String self = host.context().getPackageName();
        for (String pkg : panelApps.keySet()) {
            if (pkg.equals(self) || "com.oculus.vrshell".equals(pkg) || "com.oculus.shellenv".equals(pkg)) {
                continue;
            }
            if (added.add(pkg)) addTile(byPkg.get(pkg));
        }
        if (foregroundVrPkg != null && added.add(foregroundVrPkg)) {
            addTile(byPkg.get(foregroundVrPkg));
        }
    }

    private void sendSystemAction(String actionType, List<Integer> targetPanelIds) {
        if (targetPanelIds.isEmpty()) return;
        try {
            JSONArray ids = new JSONArray();
            for (int id : targetPanelIds) ids.put(id);
            JSONObject actionData = new JSONObject().put("targetPanelIds", ids);
            String json = new JSONObject()
                    .put("actionType", actionType)
                    .put("actionData", actionData)
                    .toString();
            host.sendCommand("systemAction " + json);
        } catch (JSONException e) {
            throw new IllegalStateException("Failed to build systemAction JSON", e);
        }
    }

    private void addTile(AppEntry app) {
        if (app == null) return;
        View tile = Tiles.bind(null, tiles, app);
        Tiles.style(tile, 40, 48, false, false);

        RunningApp state = runningState(app.packageName);
        if (state != null && tile instanceof LinearLayout) {
            float density = tile.getResources().getDisplayMetrics().density;
            tile.setPadding(tile.getPaddingLeft(), tile.getPaddingTop(),
                    tile.getPaddingRight(), Math.round(2 * density));
            View indicator = new View(tile.getContext());
            GradientDrawable pill = new GradientDrawable();
            pill.setCornerRadius(2 * density);
            pill.setColor(state.isBackground() ? 0xFF888888 : 0xFF4C8BF5);
            indicator.setBackground(pill);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    Math.round(16 * density), Math.round(3 * density));
            lp.topMargin = Math.round(2 * density);
            ((LinearLayout) tile).addView(indicator, lp);
        }

        tile.setOnClickListener(v -> {
            RunningApp current = runningState(app.packageName);
            if (current == null) {
                host.launch(app);
            } else if (app.vr || current.isImmersive() || current.panelIds.isEmpty()) {
                host.open("systemux://destination_ui");
            } else {
                sendSystemAction(
                        current.isBackground() ? "foregroundPanels" : "backgroundPanels",
                        current.panelIds);
            }
        });

        tile.setOnLongClickListener(v -> {
            host.showAppMenu(v, app);
            return true;
        });

        tiles.addView(tile);
    }

    private Button navButton(Context context, String label, String link) {
        Button b = new Button(context);
        b.setText(label);
        b.setAllCaps(false);
        b.setOnClickListener(v -> host.open(link));
        return b;
    }
}
