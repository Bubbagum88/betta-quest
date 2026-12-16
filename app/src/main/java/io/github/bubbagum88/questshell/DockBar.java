package io.github.bubbagum88.questshell;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.Looper;
import android.content.res.ColorStateList;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import io.github.bubbagum88.questshell.core.AppEntry;
import io.github.bubbagum88.questshell.core.BarGlyph;
import io.github.bubbagum88.questshell.core.ProcStats;
import io.github.bubbagum88.questshell.core.ForegroundApp;
import io.github.bubbagum88.questshell.core.PanelInput;
import io.github.bubbagum88.questshell.core.ShellFeature;
import io.github.bubbagum88.questshell.core.ShellHost;
import io.github.bubbagum88.questshell.core.VrDepth;
import io.github.bubbagum88.questshell.core.VrTooltips;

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
    private String lastStatusJson;
    private final Map<String, RunningApp> panelApps = new HashMap<>();
    private FrameLayout librarySlot;
    private final Map<String, RunningApp> panelServices = new HashMap<>();
    private String foregroundVrPkg;
    private Runnable activityWatch;
    private boolean otherPanelActive;

    // Status pill (spec 51) and debug tab.
    private BarGlyph batteryGlyph;
    private TextView debugReadout;
    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private long prevProcTicks = -1, prevTotalTicks = -1;
    private boolean statusListening;
    private final BroadcastReceiver batteryChanged = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) { showBattery(intent); }
    };
    private final Runnable statsTick = new Runnable() {
        @Override
        public void run() {
            updateDebugReadout();
            uiHandler.postDelayed(this, 2000);
        }
    };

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
        parent.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        parent.getRootView().setBackgroundColor(android.graphics.Color.TRANSPARENT);

        View root = LayoutInflater.from(parent.getContext()).inflate(R.layout.dock_bar, parent, false);
        bindMiniIcon(root.findViewById(R.id.btn_profile), "Profile", "systemux://profile");
        bindMiniIcon(root.findViewById(R.id.btn_notifs), "Notifications", "systemux://notifications");
        bindMiniIcon(root.findViewById(R.id.btn_quick), "Quick settings", "systemux://quick_settings");
        tiles = root.findViewById(R.id.dock_tiles);
        librarySlot = root.findViewById(R.id.library_slot);
        buildStatusPill(root);
        addDebugTab(root);
        return root;
    }

    private void bindMiniIcon(View view, String label, String link) {
        view.setOnClickListener(v -> host.open(link));
        VrDepth.set(view, VrDepth.DEFAULT_DEPTH);
        VrTooltips.attach(view, label, PanelInput.MAIN_LAYER, "top", cmd -> host.sendCommand(cmd));
    }

    private void buildStatusPill(View root) {
        Context context = root.getContext();
        int ink = context.getColor(io.github.bubbagum88.questshell.core.R.color.vr_btn_text);
        ((FrameLayout) root.findViewById(R.id.status_wifi)).addView(
                new BarGlyph(context, BarGlyph.Kind.WIFI, ink));
        batteryGlyph = new BarGlyph(context, BarGlyph.Kind.BATTERY, ink);
        ((FrameLayout) root.findViewById(R.id.status_battery)).addView(batteryGlyph);
        View pill = root.findViewById(R.id.btn_quick);
        pill.setOnClickListener(v -> host.open("systemux://quick_settings"));
        VrDepth.set(pill, VrDepth.DEFAULT_DEPTH);
        VrTooltips.attach(pill, "Quick settings", PanelInput.MAIN_LAYER, "top", cmd -> host.sendCommand(cmd));
    }

    private void showBattery(Intent intent) {
        if (batteryGlyph == null || intent == null) return;
        int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        int plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
        if (level >= 0 && scale > 0) batteryGlyph.setBattery(level / (float) scale, plugged != 0);
    }

    /**
     * The debug tab (spec 51 section 3): drawn behind the bar's right end and
     * shifted 18 dp over its edge, with three round buttons (developer settings,
     * the bug-report form, debug details; Betta's own settings are in Quick settings) and a two-line readout of
     * this process's CPU and memory. Tapping the readout opens the fuller view.
     */
    private void addDebugTab(View root) {
        Context context = root.getContext();
        float dp = context.getResources().getDisplayMetrics().density;
        LinearLayout row = root.findViewById(R.id.bar_row);
        View body = root.findViewById(R.id.bar_body);
        body.setTranslationZ(4 * dp);   // the body draws over the tab

        LinearLayout tab = new LinearLayout(context);
        tab.setOrientation(LinearLayout.HORIZONTAL);
        tab.setGravity(android.view.Gravity.CENTER_VERTICAL);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(0xFF12161F);
        bg.setCornerRadius(24 * dp);
        tab.setBackground(bg);
        tab.setPadding(Math.round(26 * dp), Math.round(8 * dp), Math.round(16 * dp), Math.round(8 * dp));

        int ink = 0xFFD7DCE6;
        LinearLayout buttons = new LinearLayout(context);
        buttons.setOrientation(LinearLayout.VERTICAL);
        LinearLayout top = new LinearLayout(context);
        top.addView(debugButton(context, BarGlyph.Kind.GEAR, ink, "Developer settings", v -> {
            try {
                host.startSystemActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
            } catch (RuntimeException ignored) {
            }
        }));
        top.addView(debugButton(context, BarGlyph.Kind.BUG, ink, "Report a bug", v -> {
            try {
                host.startSystemActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(
                        "https://github.com/Bubbagum88/betta-quest/issues/new/choose")));
            } catch (RuntimeException ignored) {
            }
        }));
        buttons.addView(top);
        buttons.addView(debugButton(context, BarGlyph.Kind.BONE, ink, "Debug details",
                v -> showDebugDetails(context)));
        tab.addView(buttons);

        debugReadout = new TextView(context);
        debugReadout.setTextColor(0xFF9AA3B5);
        debugReadout.setTextSize(8);
        debugReadout.setGravity(android.view.Gravity.CENTER);
        debugReadout.setLines(2);
        debugReadout.setPadding(Math.round(4 * dp), 0, 0, 0);
        debugReadout.setText(ProcStats.readout(0f, 0));
        debugReadout.setOnClickListener(v -> showDebugDetails(context));
        VrDepth.set(debugReadout, VrDepth.DEFAULT_DEPTH);
        tab.addView(debugReadout);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                Math.round(93 * dp), Math.round(68 * dp));
        lp.setMarginStart(Math.round(-18 * dp));
        row.addView(tab, lp);
    }

    private View debugButton(Context context, BarGlyph.Kind kind, int ink, String label, View.OnClickListener click) {
        float dp = context.getResources().getDisplayMetrics().density;
        FrameLayout button = new FrameLayout(context);
        button.setBackgroundResource(io.github.bubbagum88.questshell.core.R.drawable.vr_circle_highlight);
        button.setContentDescription(label);
        int pad = Math.round(5.5f * dp);
        button.addView(new BarGlyph(context, kind, ink), new FrameLayout.LayoutParams(
                Math.round(27 * dp) - 2 * pad, Math.round(27 * dp) - 2 * pad, android.view.Gravity.CENTER));
        button.setOnClickListener(click);
        VrDepth.set(button, VrDepth.DEFAULT_DEPTH);
        VrTooltips.attach(button, label, PanelInput.MAIN_LAYER, "top", cmd -> host.sendCommand(cmd));
        button.setLayoutParams(new LinearLayout.LayoutParams(Math.round(27 * dp), Math.round(27 * dp)));
        return button;
    }

    private long readPssMiB(Context context) {
        android.os.Debug.MemoryInfo info = new android.os.Debug.MemoryInfo();
        android.os.Debug.getMemoryInfo(info);
        return info.getTotalPss() / 1024;
    }

    private String readFirstLine(String path) {
        try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.FileReader(path))) {
            return r.readLine();
        } catch (java.io.IOException | SecurityException e) {
            return null;
        }
    }

    private void updateDebugReadout() {
        if (debugReadout == null) return;
        long total = ProcStats.totalTicks(readFirstLine("/proc/stat"));
        long proc = ProcStats.processTicks(readFirstLine("/proc/self/stat"));
        float cpu = 0f;
        if (total > 0 && proc >= 0 && prevTotalTicks > 0 && prevProcTicks >= 0) {
            cpu = ProcStats.cpuPercent(proc - prevProcTicks, total - prevTotalTicks,
                    Runtime.getRuntime().availableProcessors());
        }
        prevTotalTicks = total;
        prevProcTicks = proc;
        debugReadout.setText(ProcStats.readout(cpu, readPssMiB(debugReadout.getContext())));
    }

    /** The readout's tap: the numbers the bar's two lines cannot hold. */
    private void showDebugDetails(Context context) {
        StringBuilder text = new StringBuilder();
        text.append("Betta process: ").append(debugReadout.getText().toString().replace("\n", ", ")).append('\n');
        text.append("Wi-Fi address: ").append(wifiAddress()).append('\n');
        text.append("adb over Wi-Fi: ").append(adbEndpoint()).append('\n');
        java.io.File poses = new java.io.File("/dev/q1track/poses");
        text.append("Controller poses: ").append(poses.exists()
                ? "tracking data present (" + poses.length() + " bytes)" : "no tracking data").append('\n');
        text.append(frameTimes());
        io.github.bubbagum88.questshell.core.Dialogs.show(context, new android.app.AlertDialog.Builder(context)
                .setTitle("Debug").setMessage(text).setPositiveButton("Close", null));
    }

    /** Monado's once-a-second frame timing (three lines of key=value text), or why it is missing. */
    private String frameTimes() {
        java.io.File file = new java.io.File("/dev/q1track/frametimes");
        StringBuilder out = new StringBuilder("Frame timing:");
        if (!file.exists()) return out.append(" not available (the runtime does not write /dev/q1track/frametimes)").toString();
        try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.FileReader(file))) {
            String line;
            int n = 0;
            while ((line = r.readLine()) != null && n++ < 3) out.append("\n  ").append(line);
            if (n == 0) out.append(" file is empty");
        } catch (java.io.IOException | SecurityException e) {
            out.append(" unreadable (").append(e.getMessage()).append(')');
        }
        return out.toString();
    }

    private String wifiAddress() {
        try {
            for (java.util.Enumeration<java.net.NetworkInterface> e = java.net.NetworkInterface.getNetworkInterfaces();
                 e != null && e.hasMoreElements(); ) {
                java.net.NetworkInterface ni = e.nextElement();
                if (!ni.getName().startsWith("wlan") || !ni.isUp()) continue;
                for (java.util.Enumeration<java.net.InetAddress> a = ni.getInetAddresses(); a.hasMoreElements(); ) {
                    java.net.InetAddress addr = a.nextElement();
                    if (addr instanceof java.net.Inet4Address) return addr.getHostAddress();
                }
            }
        } catch (java.net.SocketException ignored) {
        }
        return "not connected";
    }

    private String adbEndpoint() {
        String port = null;
        try {
            Process p = new ProcessBuilder("getprop", "service.adb.tcp.port").redirectErrorStream(true).start();
            try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(p.getInputStream()))) {
                port = r.readLine();
            }
        } catch (java.io.IOException ignored) {
        }
        if (port == null || port.trim().isEmpty() || "-1".equals(port.trim()) || "0".equals(port.trim())) return "off";
        String ip = wifiAddress();
        return ("not connected".equals(ip) ? "?" : ip) + ":" + port.trim();
    }

    @Override
    public void onShow() {
        if (!statusListening) {
            statusListening = true;
            Context c = host.context();
            Intent sticky = c.registerReceiver(batteryChanged, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            showBattery(sticky);
            uiHandler.post(statsTick);
        }
        if (activityWatch == null) {
            activityWatch = ForegroundApp.watch(this::refreshForeground);
        }
        updateForegroundPackage();
        rebuildTiles();
    }

    @Override
    public void onHide() {
        if (statusListening) {
            statusListening = false;
            try { host.context().unregisterReceiver(batteryChanged); } catch (IllegalArgumentException ignored) { }
            uiHandler.removeCallbacks(statsTick);
        }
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
            JSONArray mostRecent = root.optJSONArray("mostRecent");
            String mostRecent0 = (mostRecent != null && mostRecent.length() > 0) ? mostRecent.optString(0, "") : "";
            JSONArray appState = root.optJSONArray("appState");
            if (appState != null) {
                List<String> names = new ArrayList<>();
                List<String> packages = new ArrayList<>();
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
                        packages.add(pkg);
                        states.add(topState);
                        allPanelIds.add(panelIds);
                    }
                }

                for (int i = 0; i < packages.size(); i++) {
                    String name = names.get(i);
                    String pkg = packages.get(i);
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
            iconView.setBackgroundResource(io.github.bubbagum88.questshell.core.R.drawable.vr_icon_mask);
            VrTooltips.attach(iconView, app.label, PanelInput.MAIN_LAYER, "top", cmd -> host.sendCommand(cmd));
        }, v -> {
            VrTooltips.hide(cmd -> host.sendCommand(cmd));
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
            VrTooltips.hide(cmd -> host.sendCommand(cmd));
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
            iconView.setBackgroundResource(io.github.bubbagum88.questshell.core.R.drawable.vr_icon_tile_bg);
            VrTooltips.attach(iconView, label, PanelInput.MAIN_LAYER, "top", cmd -> host.sendCommand(cmd));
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
        View tile = LayoutInflater.from(context).inflate(R.layout.dock_icon_tile, tiles, false);
        ImageView iconView = tile.findViewById(R.id.dock_tile_icon);
        iconView.setClipToOutline(true);
        iconView.setOnClickListener(onClick);
        VrDepth.set(iconView, VrDepth.DEFAULT_DEPTH);
        if (onLongClick != null) iconView.setOnLongClickListener(onLongClick);
        configureIcon.accept(iconView);

        View indicator = tile.findViewById(R.id.dock_tile_pill);
        if (state != null) {
            indicator.setVisibility(View.VISIBLE);
            indicator.setBackgroundResource(state.isBackground()
                    ? io.github.bubbagum88.questshell.core.R.drawable.vr_pill_background
                    : io.github.bubbagum88.questshell.core.R.drawable.vr_pill_active);
        }
        return tile;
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
}
