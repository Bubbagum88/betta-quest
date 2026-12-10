package io.github.bubbagum88.questshell;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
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
import io.github.bubbagum88.questshell.core.VrButtons;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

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
    private FrameLayout librarySlot;
    private final Map<String, RunningApp> panelServices = new HashMap<>();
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

        librarySlot = new FrameLayout(context);
        row.addView(librarySlot);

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
        Map<String, RunningApp> nextServices = new HashMap<>();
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

                    RunningApp entry = new RunningApp(pkg, state, allPanelIds.get(i));
                    nextServices.put(name, entry);
                    RunningApp prev = next.get(pkg);
                    if (prev == null || (prev.isBackground() && !"Background".equals(state))) {
                        next.put(pkg, entry);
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
        panelServices.clear();
        panelServices.putAll(nextServices);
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
        if (librarySlot != null) {
            librarySlot.removeAllViews();
            librarySlot.addView(systemIconTile(context, R.drawable.ic_library, "Library",
                    "systemux://library", "com.oculus.panelapp.library.LibraryPanelService"));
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
        Context context = tiles.getContext();
        float density = context.getResources().getDisplayMetrics().density;
        tiles.addView(buildIconTile(context, runningState(app.packageName), iconView -> {
            iconView.setImageDrawable(app.icon);
            iconView.setContentDescription(app.label);
            iconView.setBackground(shape(0xFF000000, 10 * density));
        }, v -> {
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
        }, v -> {
            host.showAppMenu(v, app);
            return true;
        }));
    }

    private View systemIconTile(Context context, int iconRes, String label, String link, String serviceClass) {
        float density = context.getResources().getDisplayMetrics().density;
        int iconPad = Math.round(8 * density);
        String fullName = host.context().getPackageName() + "/" + serviceClass;
        return buildIconTile(context, panelServices.get(fullName), iconView -> {
            iconView.setPadding(iconPad, iconPad, iconPad, iconPad);
            iconView.setImageResource(iconRes);
            iconView.setImageTintList(ColorStateList.valueOf(
                    context.getColor(io.github.bubbagum88.questshell.core.R.color.vr_btn_text)));
            iconView.setContentDescription(label);
            iconView.setBackground(shape(
                    context.getColor(io.github.bubbagum88.questshell.core.R.color.vr_btn_secondary),
                    10 * density));
        }, v -> {
            RunningApp current = panelServices.get(fullName);
            if (current == null || current.panelIds.isEmpty()) {
                host.open(link);
            } else {
                sendSystemAction(
                        current.isBackground() ? "foregroundPanels" : "backgroundPanels",
                        current.panelIds);
            }
        }, null);
    }

    private View buildIconTile(Context context, RunningApp state,
                               Consumer<ImageView> configureIcon,
                               View.OnClickListener onClick,
                               View.OnLongClickListener onLongClick) {
        float density = context.getResources().getDisplayMetrics().density;
        int pillSpace = Math.round(5 * density);
        int width = Math.round(44 * density);
        int iconSize = Math.round(40 * density);

        LinearLayout tile = new LinearLayout(context);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER_HORIZONTAL);
        tile.setPadding(0, pillSpace, 0, state != null ? 0 : pillSpace);
        tile.setLayoutParams(new ViewGroup.LayoutParams(width, ViewGroup.LayoutParams.WRAP_CONTENT));

        ImageView iconView = new ImageView(context);
        iconView.setLayoutParams(new LinearLayout.LayoutParams(iconSize, iconSize));
        iconView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iconView.setClipToOutline(true);
        iconView.setForeground(tileHighlight(density));
        iconView.setDefaultFocusHighlightEnabled(false);
        iconView.setOnClickListener(onClick);
        if (onLongClick != null) iconView.setOnLongClickListener(onLongClick);
        configureIcon.accept(iconView);
        tile.addView(iconView);

        if (state != null) {
            View indicator = new View(context);
            GradientDrawable pill = new GradientDrawable();
            pill.setCornerRadius(2 * density);
            pill.setColor(state.isBackground() ? 0xFF888888 : 0xFF4C8BF5);
            indicator.setBackground(pill);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    Math.round(16 * density), Math.round(3 * density));
            lp.topMargin = Math.round(2 * density);
            tile.addView(indicator, lp);
        }

        return tile;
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
