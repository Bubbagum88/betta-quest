package io.github.bubbagum88.questshell;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import io.github.bubbagum88.questshell.core.AppEntry;
import io.github.bubbagum88.questshell.core.ForegroundApp;
import io.github.bubbagum88.questshell.core.ShellFeature;
import io.github.bubbagum88.questshell.core.ShellHost;
import io.github.bubbagum88.questshell.core.Tiles;
import io.github.bubbagum88.questshell.core.VrButtons;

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
        parent.setBackgroundColor(0x00000000);
        parent.getRootView().setBackgroundColor(0x00000000);
        Context context = parent.getContext();
        float density = context.getResources().getDisplayMetrics().density;

        LinearLayout row = new LinearLayout(context);
        row.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int padH = Math.round(8 * density);
        int padV = Math.round(4 * density);
        row.setPadding(padH, padV, padH, padV);
        row.setBackground(dockBackground(context, density));

        row.addView(navButton(context, "Profile", "systemux://profile"));
        row.addView(navButton(context, "Notifs", "systemux://notifications"));
        row.addView(navButton(context, "Quick", "systemux://quick_settings"));
        row.addView(navButton(context, "Settings", "systemux://settings"));

        tiles = new LinearLayout(context);
        tiles.setOrientation(LinearLayout.HORIZONTAL);
        tiles.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams tilesLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tilesLp.leftMargin = Math.round(4 * density);
        tilesLp.rightMargin = Math.round(4 * density);
        row.addView(tiles, tilesLp);

        View spacer = new View(context);
        row.addView(spacer, new LinearLayout.LayoutParams(0, 0, 1f));

        row.addView(navButton(context, "Library", "systemux://library"));

        HorizontalScrollView scroll = new HorizontalScrollView(context);
        scroll.setFillViewport(true);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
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
            JSONArray mr = root.optJSONArray("mostRecent");
            String mostRecent0 = (mr != null && mr.length() > 0) ? mr.optString(0, "") : "";
            JSONArray appState = root.optJSONArray("appState");
            if (appState != null) {
                List<String> names = new ArrayList<>();
                List<String> pkgs = new ArrayList<>();
                List<String> states = new ArrayList<>();
                List<List<Integer>> allPanelIds = new ArrayList<>();
                boolean hasFocused = false;
                int fgCount = 0;

                for (int i = 0; i < appState.length(); i++) {
                    JSONObject app = appState.optJSONObject(i);
                    if (app == null) continue;
                    String name = app.optString("name", "");
                    int slash = name.indexOf('/');
                    String pkg = slash > 0 ? name.substring(0, slash) : name;
                    String topState = "";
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
                            if ("Focused".equals(pState)) topState = "Focused";
                            else if ("Foreground".equals(pState) && !"Focused".equals(topState)) topState = "Foreground";
                            else if (topState.isEmpty()) topState = pState;

                            int id = panel.optInt("panelId", -1);
                            if (id >= 0) panelIds.add(id);
                        }
                    }
                    if (topState.isEmpty()) topState = app.optString("state", "");
                    if ("Focused".equals(topState)) hasFocused = true;
                    else if ("Foreground".equals(topState)) fgCount++;

                    if (!pkg.isEmpty()) {
                        names.add(name);
                        pkgs.add(pkg);
                        states.add(topState);
                        allPanelIds.add(panelIds);
                    }
                }

                for (int i = 0; i < pkgs.size(); i++) {
                    String name = names.get(i);
                    String pkg = pkgs.get(i);
                    String state = states.get(i);
                    if ("Foreground".equals(state) && (hasFocused || (fgCount > 1 && name.equals(mostRecent0)))) {
                        state = "Background";
                    }
                    RunningApp prev = next.get(pkg);
                    if (prev == null || (prev.isBackground() && !"Background".equals(state))) {
                        next.put(pkg, new RunningApp(pkg, state, allPanelIds.get(i)));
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
        Context context = tiles.getContext();
        float density = context.getResources().getDisplayMetrics().density;

        Map<String, AppEntry> byPkg = new HashMap<>();
        Set<String> visible = new HashSet<>();
        for (AppEntry app : apps) {
            byPkg.put(app.packageName, app);
            if (!app.hidden) visible.add(app.packageName);
        }

        Set<String> added = new HashSet<>();
        List<String> pins = host.pins().list();
        int pinnedCount = 0;
        for (String pkg : pins) {
            if (added.add(pkg)) {
                AppEntry app = byPkg.get(pkg);
                if (app != null) {
                    addTile(app);
                    pinnedCount++;
                }
            }
        }

        List<String> recents = host.recents().visible(pins, visible);
        List<AppEntry> validRecents = new ArrayList<>();
        for (String pkg : recents) {
            if (!added.contains(pkg)) {
                AppEntry app = byPkg.get(pkg);
                if (app != null) {
                    validRecents.add(app);
                }
            }
        }

        // Separator between pinned and recents ONLY if both exist
        if (pinnedCount > 0 && !validRecents.isEmpty()) {
            tiles.addView(createSeparator(context, density));
        }

        for (AppEntry app : validRecents) {
            added.add(app.packageName);
            addTile(app);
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
        float density = tile.getResources().getDisplayMetrics().density;

        int pillSpace = Math.round(5 * density);
        tile.setPadding(0, pillSpace, 0, pillSpace);
        Tiles.style(tile, 40, 44, false, false);
        tile.setBackground(null); // No background on the container

        ImageView iconView = tile.findViewById(io.github.bubbagum88.questshell.core.R.id.icon);
        if (iconView != null) {
            iconView.setClipToOutline(true);
            iconView.setBackground(shape(0xFF000000, 10 * density));

            iconView.setForeground(tileHighlight(density));
            iconView.setDefaultFocusHighlightEnabled(false);

            iconView.setOnClickListener(v -> {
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

            iconView.setOnLongClickListener(v -> {
                host.showAppMenu(v, app);
                return true;
            });
        }

        RunningApp state = runningState(app.packageName);
        if (state != null && tile instanceof LinearLayout) {
            tile.setPadding(0, pillSpace, 0, 0);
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

        tiles.addView(tile);
    }

    private Button navButton(Context context, String label, String link) {
        Button b = VrButtons.make(context, label, VrButtons.Style.PILL, v -> host.open(link));
        float density = context.getResources().getDisplayMetrics().density;
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = Math.round(4 * density);
        b.setLayoutParams(lp);
        return b;
    }

    private static View createSeparator(Context context, float density) {
        View sep = new View(context);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                Math.round(1.5f * density), Math.round(28 * density));
        lp.leftMargin = Math.round(6 * density);
        lp.rightMargin = Math.round(6 * density);
        sep.setLayoutParams(lp);
        sep.setBackgroundColor(context.getColor(io.github.bubbagum88.questshell.core.R.color.vr_dock_separator));
        return sep;
    }

    private static Drawable dockBackground(Context context, float density) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(context.getColor(io.github.bubbagum88.questshell.core.R.color.vr_dock_bg));
        d.setCornerRadius(24 * density);
        return d;
    }

    private static Drawable tileHighlight(float density) {
        float r = 10 * density;
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed}, shape(0x44000000, r)); // Darken on press
        states.addState(new int[]{android.R.attr.state_hovered}, shape(0x33FFFFFF, r)); // Brighten on hover
        states.addState(new int[]{android.R.attr.state_focused}, shape(0x33FFFFFF, r));
        states.addState(new int[]{}, shape(0x00000000, r)); // Normal (transparent)
        return states;
    }

    private static GradientDrawable shape(int color, float radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        return d;
    }
}
