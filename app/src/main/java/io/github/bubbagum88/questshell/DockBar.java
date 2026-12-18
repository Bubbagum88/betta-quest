package io.github.bubbagum88.questshell;

import android.content.Context;
import android.content.res.ColorStateList;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.MotionEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import io.github.bubbagum88.questshell.core.AppEntry;
import io.github.bubbagum88.questshell.core.BarActions;
import io.github.bubbagum88.questshell.core.ForegroundApp;
import io.github.bubbagum88.questshell.core.PanelInput;
import io.github.bubbagum88.questshell.core.ShellFeature;
import io.github.bubbagum88.questshell.core.ShellHost;
import io.github.bubbagum88.questshell.core.VrDepth;
import io.github.bubbagum88.questshell.core.VrTooltips;
import io.github.bubbagum88.questshell.notifications.Note;
import io.github.bubbagum88.questshell.notifications.NotificationHub;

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
    private final Map<String, RunningApp> panelServices = new HashMap<>();
    private String foregroundVrPkg;
    private Runnable activityWatch;
    private boolean otherPanelActive;
    /** Whether this bar may show the debug tab (Home's bar panel, which leaves room for it). */
    private final boolean debugTabAllowed;
    private BarDebugTab debugTab;
    private BarStatusPill statusPill;
    /** Motion of the row (spec 60 section 8): off for the first fill, on once the row has been shown. */
    private boolean tilesBuilt, rowTransitionOn;
    private final android.animation.LayoutTransition rowTransition = makeRowTransition();
    private static final long TILE_ANIM_MS = 300;

    /** What the row keeps on each of its views, so a rebuild can tell which to keep, update or remove. */
    private static final class Shown {
        final String key;
        AppEntry app;
        Shown(String key, AppEntry app) { this.key = key; this.app = app; }
    }

    /** One wanted place in the row: made if new, updated in place if it is already there. */
    private static final class RowItem {
        final String key;
        final java.util.function.Supplier<View> make;
        final Consumer<View> update;
        RowItem(String key, java.util.function.Supplier<View> make, Consumer<View> update) {
            this.key = key; this.make = make; this.update = update;
        }
    }

    /**
     * Stock's row motion: a tile appears fading and scaling 0 to 1, goes fading and
     * scaling to -1 (through zero), and the others slide to make room, 300 ms each.
     */
    private static android.animation.LayoutTransition makeRowTransition() {
        android.animation.LayoutTransition lt = new android.animation.LayoutTransition();
        lt.setDuration(TILE_ANIM_MS);
        lt.setAnimator(android.animation.LayoutTransition.APPEARING,
                android.animation.ObjectAnimator.ofPropertyValuesHolder((Object) null,
                        android.animation.PropertyValuesHolder.ofFloat("alpha", 0f, 1f),
                        android.animation.PropertyValuesHolder.ofFloat("scaleX", 0f, 1f),
                        android.animation.PropertyValuesHolder.ofFloat("scaleY", 0f, 1f)));
        lt.setAnimator(android.animation.LayoutTransition.DISAPPEARING,
                android.animation.ObjectAnimator.ofPropertyValuesHolder((Object) null,
                        android.animation.PropertyValuesHolder.ofFloat("alpha", 1f, 0f),
                        android.animation.PropertyValuesHolder.ofFloat("scaleX", 1f, -1f),
                        android.animation.PropertyValuesHolder.ofFloat("scaleY", 1f, -1f)));
        return lt;
    }
    private View profileButton, bellButton;
    /** Notifications the user has already seen: the badge counts only those not in here (spec 60 section 7). */
    private static final Set<String> SEEN_NOTES = new HashSet<>();
    private android.graphics.drawable.GradientDrawable bellBadge;
    private boolean bellBadgeShown;
    private final Runnable notesChanged = this::updateBellBadge;

    /**
     * What the host offers for dragging a pinned tile off the bar (spec 60
     * section 5): the drag layer and drop area live in the renderer, which
     * reports where the pointer was let go.
     */
    interface DragHost {
        /** Starts the drag while the pointer is still pressed; {@code end} gets (on the drop area, v). */
        void start(android.graphics.drawable.Drawable icon, boolean removable,
                   java.util.function.BiConsumer<Boolean, Float> end);
    }

    private DragHost dragHost;

    DockBar setDragHost(DragHost dragHost) {
        this.dragHost = dragHost;
        return this;
    }

    DockBar() { this(false); }

    /** @param debugTabAllowed true where the panel is {@link BarDebugTab#ROOM_DP} wider on each side */
    DockBar(boolean debugTabAllowed) { this.debugTabAllowed = debugTabAllowed; }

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
        profileButton = root.findViewById(R.id.btn_profile);
        bellButton = root.findViewById(R.id.btn_notifs);
        bindStatusButton(profileButton, "Profile", "systemux://profile",
                PANELAPP + "profile.ProfilePanelService");
        bindStatusButton(bellButton, "Notifications", "systemux://notifications",
                PANELAPP + "notifications.NotificationsPanelService", this::markNotesSeen);
        bellButton.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> placeBellBadge());
        statusPill = new BarStatusPill(parent.getContext());
        statusPill.view().setBackgroundResource(R.drawable.bar_status_bg);
        ((FrameLayout) root.findViewById(R.id.status_slot)).addView(statusPill.view());
        // stock's quick-settings button is this pill (spec 51 section 2)
        bindStatusButton(statusPill.view(), "Quick settings", "systemux://quick_settings",
                PANELAPP + "quicksettings.QuickSettingsPanelService");
        tiles = root.findViewById(R.id.dock_tiles);
        if (debugTabAllowed && BarDebugTab.enabled(parent.getContext())) return withDebugTab(root);
        return root;
    }

    /**
     * Stock's debug tab (quest1-DECOMP spec 60 section 6) at the bar's left
     * end: the tab first, so the bar draws over the part tucked under it,
     * and the bar inset by the tab's room on both sides so it stays centred.
     */
    private View withDebugTab(View bar) {
        Context context = bar.getContext();
        float density = context.getResources().getDisplayMetrics().density;
        BarDebugTab.HoverFrame frame = new BarDebugTab.HoverFrame(context);
        debugTab = new BarDebugTab(host, context,
                context.getColor(io.github.bubbagum88.questshell.core.R.color.vr_dock_bg));
        frame.addView(debugTab.view(), new FrameLayout.LayoutParams(
                Math.round(BarDebugTab.WIDTH_DP * density), ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.Gravity.START));
        int room = Math.round(BarDebugTab.ROOM_DP * density);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        lp.leftMargin = room;
        lp.rightMargin = room;
        frame.addView(bar, lp);
        frame.bind(debugTab, bar.findViewById(R.id.btn_profile));
        return frame;
    }

    /** Opening the bell clears its badge: every notification there now counts as seen. */
    private void markNotesSeen() {
        for (Note n : NotificationHub.notes()) SEEN_NOTES.add(n.key);
        updateBellBadge();
    }

    /**
     * The bell's badge: a 10 dp dot at its top right while there is a
     * notification not seen yet (spec 60 section 7), drawn on the button's overlay.
     */
    private void updateBellBadge() {
        if (bellButton == null) return;
        Set<String> live = new HashSet<>();
        boolean unread = false;
        for (Note n : NotificationHub.notes()) {
            live.add(n.key);
            if (!SEEN_NOTES.contains(n.key)) unread = true;
        }
        SEEN_NOTES.retainAll(live);   // a gone notification need not be remembered
        if (bellBadge == null) {
            Context c = bellButton.getContext();
            bellBadge = new android.graphics.drawable.GradientDrawable();
            bellBadge.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            bellBadge.setColor(c.getColor(io.github.bubbagum88.questshell.core.R.color.vr_btn_primary));
            bellBadge.setStroke(Math.max(1, Math.round(c.getResources().getDisplayMetrics().density)),
                    c.getColor(io.github.bubbagum88.questshell.core.R.color.vr_panel_bg));
        }
        if (unread && !bellBadgeShown) {
            placeBellBadge();
            bellButton.getOverlay().add(bellBadge);
            bellBadgeShown = true;
        } else if (!unread && bellBadgeShown) {
            bellButton.getOverlay().remove(bellBadge);
            bellBadgeShown = false;
        }
    }

    private void placeBellBadge() {
        if (bellBadge == null || bellButton == null) return;
        float d = bellButton.getResources().getDisplayMetrics().density;
        int size = Math.round(10 * d), right = bellButton.getWidth() - Math.round(6 * d);
        int top = Math.round(5 * d);
        bellBadge.setBounds(right - size, top, right, top + size);
    }

    /** A status button shows "selected" while its panel is in front (spec 60 section 3). */
    private void updateSelected() {
        if (profileButton == null) return;
        profileButton.setSelected(panelInFront(PANELAPP + "profile.ProfilePanelService"));
        bellButton.setSelected(panelInFront(PANELAPP + "notifications.NotificationsPanelService"));
        statusPill.view().setSelected(panelInFront(PANELAPP + "quicksettings.QuickSettingsPanelService"));
    }

    private boolean panelInFront(String serviceClass) {
        RunningApp panel = panelServices.get(host.context().getPackageName() + "/" + serviceClass);
        return panel != null && !panel.panelIds.isEmpty() && !panel.isBackground();
    }

    /** Where stock-hosted Betta's status panels live (the same names its panel targets use). */
    private static final String PANELAPP = "com.oculus.panelapp.";

    /**
     * A status button toggles its panel (spec 60 section 3): panels sent to
     * the background come forward, panels in front go back, and with none
     * open the route opens. Where no panel service of that name is running
     * (Home hosts these screens itself) it simply opens the route.
     */
    private void bindStatusButton(View view, String label, String link, String serviceClass) {
        bindStatusButton(view, label, link, serviceClass, null);
    }

    private void bindStatusButton(View view, String label, String link, String serviceClass,
                                  Runnable onPress) {
        view.setOnClickListener(v -> {
            if (onPress != null) onPress.run();
            RunningApp panel = panelServices.get(host.context().getPackageName() + "/" + serviceClass);
            boolean has = panel != null && !panel.panelIds.isEmpty();
            switch (BarActions.statusButton(has && panel.isBackground(), has && !panel.isBackground())) {
                case FOREGROUND: sendSystemAction("foregroundPanels", panel.panelIds); break;
                case BACKGROUND: sendSystemAction("backgroundPanels", panel.panelIds); break;
                default: host.open(link); break;
            }
        });
        VrDepth.set(view, VrDepth.DEFAULT_DEPTH);
        VrTooltips.attach(view, label, PanelInput.MAIN_LAYER, "top", cmd -> host.sendCommand(cmd));
    }

    @Override
    public void onShow() {
        if (activityWatch == null) {
            activityWatch = ForegroundApp.watch(this::refreshForeground);
        }
        updateForegroundPackage();
        rebuildTiles();
        if (debugTab != null) debugTab.resume();
        if (statusPill != null) statusPill.resume();
        NotificationHub.watch(notesChanged);
        updateBellBadge();
    }

    @Override
    public void onHide() {
        if (debugTab != null) debugTab.stop();
        if (statusPill != null) statusPill.stop();
        NotificationHub.unwatch(notesChanged);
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
        updateSelected();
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
        Context context = tiles.getContext();
        float density = context.getResources().getDisplayMetrics().density;

        Map<String, AppEntry> byPkg = new HashMap<>();
        Set<String> visible = new HashSet<>();
        for (AppEntry app : apps) {
            byPkg.put(app.packageName, app);
            if (!app.hidden) visible.add(app.packageName);
        }

        List<RowItem> items = new ArrayList<>();
        Set<String> added = new HashSet<>();
        List<String> pins = host.pins().list();
        for (String pkg : pins) {
            if (added.add(pkg)) {
                AppEntry app = byPkg.get(pkg);
                if (app != null) items.add(appItem(app));
            }
        }

        // Library follows the pins; a divider then separates what comes after it
        items.add(libraryItem(context));
        int afterLibrary = items.size();

        for (String pkg : host.recents().visible(pins, visible)) {
            if (!added.contains(pkg)) {
                AppEntry app = byPkg.get(pkg);
                if (app != null) {
                    added.add(pkg);
                    items.add(appItem(app));
                }
            }
        }

        String self = host.context().getPackageName();
        for (String pkg : panelApps.keySet()) {
            if (pkg.equals(self) || "com.oculus.vrshell".equals(pkg) || "com.oculus.shellenv".equals(pkg)) {
                continue;
            }
            AppEntry app = byPkg.get(pkg);
            if (app != null && added.add(pkg)) items.add(appItem(app));
        }
        if (foregroundVrPkg != null && added.add(foregroundVrPkg)) {
            AppEntry app = byPkg.get(foregroundVrPkg);
            if (app != null) items.add(appItem(app));
        }
        if (items.size() > afterLibrary) {
            items.add(afterLibrary, new RowItem("divider", () -> {
                View sep = createSeparator(context, density);
                sep.setTag(new Shown("divider", null));
                return sep;
            }, v -> { }));
        }
        reconcileRow(items);
    }

    /**
     * Brings the row to the wanted items without rebuilding it whole, so stock's
     * motion can play (spec 60 section 8): tiles that are gone leave, new ones
     * arrive, the rest are updated where they stand and slide to make room. A
     * change of order is done without motion.
     */
    private void reconcileRow(List<RowItem> items) {
        Map<String, View> have = new java.util.LinkedHashMap<>();
        for (int i = 0; i < tiles.getChildCount(); i++) {
            View c = tiles.getChildAt(i);
            if (c.getTag() instanceof Shown) have.put(((Shown) c.getTag()).key, c);
        }
        Set<String> want = new HashSet<>();
        for (RowItem it : items) want.add(it.key);
        List<String> keptNow = new ArrayList<>(), keptWanted = new ArrayList<>();
        for (String k : have.keySet()) if (want.contains(k)) keptNow.add(k);
        for (RowItem it : items) if (have.containsKey(it.key)) keptWanted.add(it.key);
        boolean reorder = !keptNow.equals(keptWanted);

        setRowTransition(tilesBuilt && !reorder);
        for (Map.Entry<String, View> e : have.entrySet()) {
            if (!want.contains(e.getKey())) tiles.removeView(e.getValue());
        }
        if (reorder) {
            for (int i = 0; i < keptWanted.size(); i++) {
                View v = have.get(keptWanted.get(i));
                if (tiles.getChildAt(i) != v) {
                    tiles.removeView(v);
                    tiles.addView(v, i);
                }
            }
        }
        for (int p = 0; p < items.size(); p++) {
            RowItem it = items.get(p);
            View existing = have.get(it.key);
            if (existing != null) it.update.accept(existing);
            else tiles.addView(it.make.get(), p);
        }
        if (!apps.isEmpty()) tilesBuilt = true;
        setRowTransition(tilesBuilt);
    }

    /** Switching the transition cancels what it is playing, so only do it when it changes. */
    private void setRowTransition(boolean on) {
        if (on == rowTransitionOn) return;
        tiles.setLayoutTransition(on ? rowTransition : null);
        rowTransitionOn = on;
    }

    private RowItem appItem(AppEntry first) {
        final Context context = tiles.getContext();
        return new RowItem(first.packageName, () -> {
            Shown shown = new Shown(first.packageName, first);
            View tile = buildAppTile(context, shown);
            tile.setTag(shown);
            return tile;
        }, tile -> {
            Shown shown = (Shown) tile.getTag();
            shown.app = first;
            refreshAppTile(tile, shown);
        });
    }

    private RowItem libraryItem(Context context) {
        final String fullName = host.context().getPackageName()
                + "/com.oculus.panelapp.library.LibraryPanelService";
        return new RowItem("library", () -> {
            View tile = systemIconTile(context, R.drawable.ic_library, "Library",
                    "systemux://library", "com.oculus.panelapp.library.LibraryPanelService");
            tile.setTag(new Shown("library", null));
            return tile;
        }, tile -> applyIndicator(tile, panelServices.get(fullName)));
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

    /**
     * Press and hold a pinned tile 300 ms without leaving it and the host's
     * drag starts; letting go over the drop area above the bar's far 80 %
     * unpins it (spec 60 section 5, rule in {@link BarActions#dropUnpins}).
     * Only pinned apps can be dragged off; others keep their long-press menu.
     * Pokes are not told apart from pointer presses here, so they can start
     * a drag too.
     */
    private void attachDrag(View icon, View tile, Shown shown) {
        final Handler hold = new Handler(Looper.getMainLooper());
        final boolean[] pressed = {false};
        final Runnable fire = () -> {
            AppEntry app = shown.app;
            if (!pressed[0] || dragHost == null || app == null || !host.pins().contains(app.packageName)) return;
            VrTooltips.hide(cmd -> host.sendCommand(cmd));
            tile.setAlpha(0.4f);   // the tile left on the bar is tinted while its icon is away
            dragHost.start(app.icon, true, (onDropArea, v) -> {
                tile.setAlpha(1f);
                if (BarActions.dropUnpins(onDropArea, v, true)) {
                    host.pins().remove(app.packageName);
                    rebuildTiles();
                }
            });
        };
        icon.setOnTouchListener((v, ev) -> {
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    pressed[0] = true;
                    hold.postDelayed(fire, BarActions.clampHold(BarActions.DRAG_HOLD_MS));
                    break;
                case MotionEvent.ACTION_MOVE:
                    if (ev.getX() < 0 || ev.getY() < 0 || ev.getX() > v.getWidth() || ev.getY() > v.getHeight()) {
                        pressed[0] = false;
                        hold.removeCallbacks(fire);
                    }
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    pressed[0] = false;
                    hold.removeCallbacks(fire);
                    break;
                default:
                    break;
            }
            return false;
        });
    }

    private View buildAppTile(Context context, Shown shown) {
        View appTile = buildIconTile(context, null, iconView -> {
            VrTooltips.attach(iconView, () -> shown.app.label, null, PanelInput.MAIN_LAYER, "top",
                    300, cmd -> host.sendCommand(cmd));
        }, v -> {
            AppEntry app = shown.app;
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
            host.showAppMenu(v, shown.app);
            return true;
        });
        attachDrag(appTile.findViewById(R.id.dock_tile_icon), appTile, shown);
        refreshAppTile(appTile, shown);
        return appTile;
    }

    /** Puts the app's icon, label and running dot on its tile, where it stands. */
    private void refreshAppTile(View tile, Shown shown) {
        ImageView icon = tile.findViewById(R.id.dock_tile_icon);
        icon.setImageDrawable(shown.app.icon);
        icon.setContentDescription(shown.app.label);
        applyIndicator(tile, runningState(shown.app.packageName));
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
            // stock shows the Library tile's tooltip at once; status buttons wait 300 ms
            VrTooltips.attach(iconView, label, PanelInput.MAIN_LAYER, "top", 0, cmd -> host.sendCommand(cmd));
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
        iconView.setOnClickListener(onClick);
        VrDepth.set(iconView, VrDepth.DEFAULT_DEPTH);
        if (onLongClick != null) iconView.setOnLongClickListener(onLongClick);
        configureIcon.accept(iconView);

        applyIndicator(tile, state);
        return tile;
    }

    /**
     * Stock's dot shows for an app with a panel in front or immersive; one with
     * its panels sent to the background shows none (spec 60 section 2).
     */
    private static void applyIndicator(View tile, RunningApp state) {
        View indicator = tile.findViewById(R.id.dock_tile_pill);
        if (state != null && !state.isBackground()) {
            indicator.setVisibility(View.VISIBLE);
            indicator.setBackgroundResource(io.github.bubbagum88.questshell.core.R.drawable.vr_running_dot);
        } else {
            indicator.setVisibility(View.INVISIBLE);
        }
    }

    private static View createSeparator(Context context, float density) {
        View sep = new View(context);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                Math.round(2 * density), Math.round(34 * density));
        lp.leftMargin = Math.round(4 * density);
        lp.rightMargin = Math.round(6 * density);
        sep.setLayoutParams(lp);
        sep.setBackgroundColor(context.getColor(io.github.bubbagum88.questshell.core.R.color.vr_dock_separator));
        return sep;
    }
}
