package io.github.bubbagum88.questshell.settings;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.StatFs;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.format.Formatter;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import io.github.bubbagum88.questshell.core.AppEntry;
import io.github.bubbagum88.questshell.core.Route;
import io.github.bubbagum88.questshell.core.ShellFeature;
import io.github.bubbagum88.questshell.core.ShellHost;
import io.github.bubbagum88.questshell.core.Storage;
import io.github.bubbagum88.questshell.core.Theme;
import io.github.bubbagum88.questshell.core.ThemeApply;
import io.github.bubbagum88.questshell.core.Themes;

import java.util.List;

/**
 * Settings in the v50 stock panel's arrangement (quest1-DECOMP spec 59
 * section 5, read from the decompiled panel; plan in
 * docs/SETTINGS-STOCK-LOOK.md). The first page is a search bar over a grid of
 * category tiles (title and a summary line). A tile opens its category: a
 * side nav on the left lists its sections with a button back to the grid,
 * and the content on the right shows one section under a toolbar title. A
 * plain open shows the section last opened if that was under an hour ago,
 * otherwise the grid ({@link SettingsReopen}). Links
 * {@code systemux://settings/<category or old page>/<section>} open a
 * section. Betta's own code and drawing; sizes in {@link SettingsStyle},
 * colours from the current theme.
 */
public final class SettingsFeature implements ShellFeature {
    /** Betta's own sections, each in its stock category. */
    private static SettingsPages<SettingsSection> ownSections() {
        return new SettingsPages<SettingsSection>()
            .add("network", "adb", "Wireless adb", new AdbSection(), "adb", "debugging", "port", "wifi")
            .add("bluetooth", "controllers", "Controllers", new PairingSection(), "pair", "touch", "controller")
            .add("controllers", "mapping", "Button remapping", new ButtonMappingSection(),
                    "remap", "buttons", "swap", "accessibility", "controller", "trigger", "grip")
            .add("display", "brightness", "Brightness (test)", new BrightnessSection(), "screen", "brightness")
            .add("display", "backlight", "Backlight", new HelperSections.Backlight(), "persistence", "screen")
            .add("display", "stereo", "3D", new StereoSection(), "3d", "stereo", "depth")
            .add("environment", "homes", "Homes", new HomesSection(), "home", "environment", "room", "dome", "scene")
            .add("customization", "appearance", "Appearance", new AppearanceSection(), "theme", "layout", "colour", "color", "skin")
            .add("apps", "android", "Android settings", new AndroidPagesSection(),
                    "apps", "permissions", "developer", "android")
            .add("apps", "permissions", "Permissions", new PermissionGroupsSection(),
                    "permissions", "camera", "microphone", "location", "contacts", "privacy")
            .add("apps", "manage", "Manage apps", new AppsSection(),
                    "app info", "permissions", "force stop", "clear data", "uninstall", "remove", "version", "size")
            .add("apps", "applocks", "App locks", new AppLocksSection(),
                    "lock", "locked", "pin", "password", "protect", "parental")
            .add("personalization", "library", "Library", new LibraryPersonalizationSection(),
                    "library", "sort", "filter", "default", "order")
            .add("apps", "names", "Hide and rename apps", new AppNamesSection(),
                    "hide", "hidden", "rename", "name", "label")
            .add("notifications", "notifications", "Notifications", new NotificationsSection(),
                    "notification", "toast", "alert", "sound", "mute")
            .add("storage", "storage", "Storage", new StorageSection(), "space", "free", "size")
            .add("telemetry", "meta", "Telemetry", new TelemetrySection(), "privacy", "analytics", "logging")
            .add("customization", "pins", "Pinned apps", new PinsSection(), "pin", "dock", "order", "favourite")
            .add("customization", "led", "Status LED", new HelperSections.Led(), "led", "light", "colour", "color")
            .add("power", "fan", "Fan", new HelperSections.Fan(), "fan", "cooling", "temperature", "rpm")
            .add("backup", "settings-file", "Export and import", new BackupSection(),
                    "export", "import", "backup", "restore", "file", "settings")
            .add("system", "about", "About", new AboutSection(), "version", "build", "lineage", "android", "model", "software")
            .add("apps", "rootaccess", "Root access", new HelperSections.RootAccess(), "root", "adb", "developer", "su");
    }

    /**
     * Betta's sections plus QuestEnhancer's tweaks (its catalog, one section
     * each in the category for its area), so QE's fixes live in Settings too.
     */
    static SettingsPages<SettingsSection> build(Context context) {
        SettingsPages<SettingsSection> pages = ownSections();
        for (SettingCatalogue.Group group : SettingCatalogue.groups()) {
            pages.add(group.page, group.id, group.title, new CatalogueSection(group), group.keywords);
        }
        for (Tweak tweak : TweakCatalog.load(context)) {
            pages.add(tweak.page(), "qe-" + tweak.id, tweak.name, new TweakSection(tweak),
                    tweak.area, tweak.id, "questenhancer", "qe");
        }
        return pages;
    }

    private static final String PREFS = "settings_nav";
    private static final String KEY_PATH = "last_section";
    private static final String KEY_AT = "last_section_at";

    private SettingsPages<SettingsSection> pages;
    private ShellHost host;
    private Theme theme;
    private FrameLayout root;
    private SettingsReopen reopen;
    /** A link that came before the view was built. */
    private String pendingPath;
    /** The section on screen came from a search result (toolbar Back returns to the grid). */
    private boolean fromSearch;

    public SettingsFeature() {}

    /** Settings opened at {@code page} or {@code page/section} (the controller settings panel, say). */
    public SettingsFeature(String startPath) {
        pendingPath = startPath;
    }

    @Override public io.github.bubbagum88.questshell.core.Slot slot() { return io.github.bubbagum88.questshell.core.Slot.SETTINGS; }
    @Override public String title() { return "Settings"; }

    @Override public boolean fillsSpace() { return true; }

    @Override
    public View createView(ShellHost host, ViewGroup parent) {
        this.host = host;
        Context context = parent.getContext();
        theme = Themes.current(context);
        pages = build(context);
        SharedPreferences prefs = Storage.prefs(context, PREFS);
        reopen = new SettingsReopen(prefs.getString(KEY_PATH, null), prefs.getLong(KEY_AT, 0));
        root = new FrameLayout(context);
        root.setBackgroundColor(theme.bg);
        String start = pendingPath != null ? pendingPath : reopen.start(System.currentTimeMillis());
        pendingPath = null;
        SettingsPages.Entry<SettingsSection> entry = start == null ? null : pages.find(start);
        if (entry != null) showSection(entry, false);
        else showGrid("");
        return root;
    }

    /** {@code systemux://settings/<page>/<section>} opens that section; a bare link applies the reopen rule. */
    @Override
    public void onLink(Route route) {
        if (!"settings".equals(route.destination())) return;
        if (root == null) {
            if (!route.path().isEmpty()) pendingPath = route.path();
            return;
        }
        String path = route.path().isEmpty() ? reopen.start(System.currentTimeMillis()) : route.path();
        SettingsPages.Entry<SettingsSection> entry = path == null ? null : pages.find(path);
        if (entry != null) showSection(entry, false);
        else showGrid("");
    }

    // ---- First page: search bar over the category grid ----

    private void showGrid(String query) {
        Context context = root.getContext();
        reopen.forget();
        save();
        fromSearch = false;
        root.removeAllViews();
        LinearLayout page = new LinearLayout(context);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(SettingsStyle.GRID_MARGIN), dp(SettingsStyle.GRID_MARGIN),
                dp(SettingsStyle.GRID_MARGIN), 0);

        EditText search = new EditText(context);
        search.setHint("Search settings");
        search.setSingleLine(true);
        search.setImeOptions(EditorInfo.IME_ACTION_GO);
        search.setTextSize(TypedValue.COMPLEX_UNIT_SP, SettingsStyle.BODY1);
        search.setTextColor(theme.text);
        search.setHintTextColor(theme.textMuted);
        search.setPadding(dp(16), 0, dp(16), 0);
        search.setGravity(Gravity.CENTER_VERTICAL);
        search.setBackground(round(SettingsStyle.FILL_WHITE_10, SettingsStyle.FIELD_CORNER));
        search.setText(query);
        LinearLayout.LayoutParams searchLp = new LinearLayout.LayoutParams(
                dp(SettingsStyle.SEARCH_WIDTH), dp(SettingsStyle.SEARCH_HEIGHT));
        searchLp.gravity = Gravity.CENTER_HORIZONTAL;
        searchLp.bottomMargin = dp(SettingsStyle.GRID_MARGIN);
        page.addView(search, searchLp);

        ScrollView scroll = new ScrollView(context);
        LinearLayout below = new LinearLayout(context);
        below.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(below);
        page.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(page, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        fillGrid(below, query);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) { fillGrid(below, s.toString()); }
        });
        // Enter (or the keyboard's Go) opens the first result (spec 08); Back while searching clears it (spec 59).
        search.setOnEditorActionListener((v, action, event) -> {
            boolean enter = action == EditorInfo.IME_ACTION_GO
                    || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                        && event.getAction() == KeyEvent.ACTION_UP);
            if (!enter) return false;
            List<SettingsPages.Entry<SettingsSection>> results = pages.search(v.getText().toString());
            if (!results.isEmpty()) showSection(results.get(0), true);
            return true;
        });
        search.setOnKeyListener((v, code, event) -> {
            if (code != KeyEvent.KEYCODE_BACK || event.getAction() != KeyEvent.ACTION_UP) return false;
            if (search.getText().length() == 0) return false;
            search.setText("");
            return true;
        });
    }

    private void fillGrid(LinearLayout box, String query) {
        Context context = box.getContext();
        box.removeAllViews();
        if (query.trim().isEmpty()) {
            LinearLayout row = null;
            int i = 0;
            for (SettingsPages.Page<SettingsSection> category : pages.home()) {
                if (i % SettingsStyle.GRID_COLUMNS == 0) {
                    row = new LinearLayout(context);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    lp.gravity = Gravity.CENTER_HORIZONTAL;
                    if (i > 0) lp.topMargin = dp(SettingsStyle.TILE_GAP);
                    box.addView(row, lp);
                }
                LinearLayout.LayoutParams tileLp = new LinearLayout.LayoutParams(
                        dp(SettingsStyle.TILE_WIDTH), dp(SettingsStyle.TILE_HEIGHT));
                if (i % SettingsStyle.GRID_COLUMNS > 0) tileLp.leftMargin = dp(SettingsStyle.TILE_GAP);
                row.addView(tile(context, category), tileLp);
                i++;
            }
            return;
        }
        List<SettingsPages.Entry<SettingsSection>> results = pages.search(query);
        View gap = new View(context);
        box.addView(gap, new LinearLayout.LayoutParams(1, dp(SettingsStyle.RESULTS_TOP - SettingsStyle.GRID_MARGIN)));
        if (results.isEmpty()) {
            TextView none = label(context, "No settings match \"" + query.trim() + "\".", SettingsStyle.BODY1, false);
            none.setTextColor(theme.textMuted);
            none.setGravity(Gravity.CENTER_HORIZONTAL);
            box.addView(none, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        for (SettingsPages.Entry<SettingsSection> entry : results) {
            box.addView(resultRow(context, entry), rowParams());
        }
        box.addView(new View(context), new LinearLayout.LayoutParams(1, dp(SettingsStyle.RESULTS_BOTTOM)));
    }

    /** A grid tile: title and one summary line on a card, opening the category's first section. */
    private View tile(Context context, SettingsPages.Page<SettingsSection> category) {
        LinearLayout tile = new LinearLayout(context);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.BOTTOM);
        tile.setPadding(dp(16), dp(12), dp(16), dp(12));
        tile.setBackground(round(theme.tileBg, theme.radiusTile));
        TextView glyph = label(context, CategoryGlyphs.of(category.id), 18, false);
        glyph.setGravity(Gravity.CENTER);
        glyph.setBackground(round(SettingsStyle.FILL_WHITE_10, SettingsStyle.TILE_GLYPH_SIZE / 2));
        LinearLayout.LayoutParams glyphLp = new LinearLayout.LayoutParams(
                dp(SettingsStyle.TILE_GLYPH_SIZE), dp(SettingsStyle.TILE_GLYPH_SIZE));
        glyphLp.bottomMargin = dp(8);
        tile.addView(glyph, glyphLp);
        tile.addView(label(context, category.title, SettingsStyle.BODY1, true));
        String summary = "storage".equals(category.id) ? freeSpace(context) : category.subtitle();
        if (summary.isEmpty()) summary = "Nothing here yet in this build";
        TextView sub = label(context, summary, SettingsStyle.BODY2, false);
        sub.setTextColor(theme.textMuted);
        sub.setMaxLines(2);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        tile.addView(sub);
        tile.setFocusable(true);
        tile.setClickable(true);
        tile.setOnClickListener(v -> {
            if (category.entries.isEmpty()) showEmpty(category);
            else showSection(category.entries.get(0), false);
        });
        return tile;
    }

    /** A search result: "Category › Section" on a row. */
    private View resultRow(Context context, SettingsPages.Entry<SettingsSection> entry) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(SettingsStyle.ROW_MIN_HEIGHT));
        row.setPadding(dp(SettingsStyle.ROW_PADDING_H), dp(SettingsStyle.ROW_PADDING_V),
                dp(SettingsStyle.ROW_PADDING_H), dp(SettingsStyle.ROW_PADDING_V));
        row.setBackground(round(SettingsStyle.FILL_WHITE_10, SettingsStyle.CARD_CORNER));
        row.addView(label(context, entry.title, SettingsStyle.BODY1, true));
        TextView where = label(context, entry.page.title, SettingsStyle.BODY2, false);
        where.setTextColor(theme.textMuted);
        row.addView(where);
        row.setClickable(true);
        row.setOnClickListener(v -> showSection(entry, true));
        return row;
    }

    // ---- A category: side nav plus one section ----

    private void showEmpty(SettingsPages.Page<SettingsSection> category) {
        showCategory(category, null, false);
    }

    private void showSection(SettingsPages.Entry<SettingsSection> entry, boolean viaSearch) {
        reopen.opened(entry.link(), System.currentTimeMillis());
        save();
        showCategory(entry.page, entry, viaSearch);
    }

    private void showCategory(SettingsPages.Page<SettingsSection> category,
                              SettingsPages.Entry<SettingsSection> open, boolean viaSearch) {
        Context context = root.getContext();
        fromSearch = viaSearch;
        root.removeAllViews();
        LinearLayout frame = new LinearLayout(context);
        frame.setOrientation(LinearLayout.HORIZONTAL);
        frame.addView(sideNav(context, category, open), new LinearLayout.LayoutParams(
                dp(SettingsStyle.NAV_WIDTH), ViewGroup.LayoutParams.MATCH_PARENT));
        frame.addView(content(context, category, open), new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        root.addView(frame, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private View sideNav(Context context, SettingsPages.Page<SettingsSection> category,
                         SettingsPages.Entry<SettingsSection> open) {
        LinearLayout nav = new LinearLayout(context);
        nav.setOrientation(LinearLayout.VERTICAL);
        nav.setBackgroundColor(theme.sidebar);
        nav.setPadding(dp(SettingsStyle.NAV_LEFT), dp(SettingsStyle.TOOLBAR_TOP),
                dp(SettingsStyle.NAV_PADDING), dp(SettingsStyle.NAV_PADDING));

        // Title row: a round button back to the grid, then the category's name.
        LinearLayout head = new LinearLayout(context);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView grid = label(context, "\u2039", 20, true);
        grid.setGravity(Gravity.CENTER);
        grid.setBackground(round(SettingsStyle.FILL_WHITE_10, SettingsStyle.BACK_SIZE / 2));
        grid.setContentDescription("All settings");
        grid.setClickable(true);
        grid.setOnClickListener(v -> showGrid(""));
        head.addView(grid, new LinearLayout.LayoutParams(dp(SettingsStyle.BACK_SIZE), dp(SettingsStyle.BACK_SIZE)));
        TextView title = label(context, category.title, SettingsStyle.BODY1, true);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        titleLp.leftMargin = dp(SettingsStyle.NAV_ITEM_INSET);
        head.addView(title, titleLp);
        nav.addView(head, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                dp(SettingsStyle.TOOLBAR_HEIGHT)));

        ScrollView scroll = new ScrollView(context);
        LinearLayout items = new LinearLayout(context);
        items.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(items);
        for (SettingsPages.Entry<SettingsSection> entry : category.entries) {
            TextView item = label(context, entry.title, SettingsStyle.BODY1, false);
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setMinHeight(dp(SettingsStyle.NAV_ITEM_MIN_HEIGHT));
            item.setPadding(dp(SettingsStyle.NAV_ITEM_INSET + 8), dp(SettingsStyle.NAV_ITEM_PADDING_V) / 2,
                    dp(SettingsStyle.NAV_ITEM_INSET), dp(SettingsStyle.NAV_ITEM_PADDING_V) / 2);
            boolean selected = entry == open;
            if (selected) {
                item.setBackground(round(SettingsStyle.FILL_WHITE_10, SettingsStyle.NAV_ITEM_CORNER));
                item.setTypeface(Typeface.DEFAULT_BOLD);
            } else {
                item.setTextColor(theme.textMuted);
            }
            item.setClickable(true);
            item.setOnClickListener(v -> showSection(entry, false));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(SettingsStyle.NAV_ITEM_GAP);
            items.addView(item, lp);
        }
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        scrollLp.topMargin = dp(SettingsStyle.NAV_PADDING);
        nav.addView(scroll, scrollLp);
        return nav;
    }

    private View content(Context context, SettingsPages.Page<SettingsSection> category,
                         SettingsPages.Entry<SettingsSection> open) {
        FrameLayout area = new FrameLayout(context);

        // Toolbar: Back (only after a search result, to the grid) and the section title, centred.
        FrameLayout toolbar = new FrameLayout(context);
        TextView title = label(context, open == null ? category.title : open.title, SettingsStyle.BODY1, true);
        title.setGravity(Gravity.CENTER);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        FrameLayout.LayoutParams titleLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        titleLp.leftMargin = titleLp.rightMargin = dp(SettingsStyle.BACK_SIZE + SettingsStyle.BACK_GAP);
        toolbar.addView(title, titleLp);
        if (fromSearch) {
            TextView back = label(context, "\u2039", 20, true);
            back.setGravity(Gravity.CENTER);
            back.setBackground(round(SettingsStyle.FILL_WHITE_10, SettingsStyle.BACK_SIZE / 2));
            back.setContentDescription("Back");
            back.setClickable(true);
            back.setOnClickListener(v -> showGrid(""));
            FrameLayout.LayoutParams backLp = new FrameLayout.LayoutParams(
                    dp(SettingsStyle.BACK_SIZE), dp(SettingsStyle.BACK_SIZE), Gravity.START | Gravity.CENTER_VERTICAL);
            backLp.leftMargin = dp(SettingsStyle.BACK_GAP);
            toolbar.addView(back, backLp);
        }
        FrameLayout.LayoutParams toolbarLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(SettingsStyle.TOOLBAR_HEIGHT), Gravity.TOP);
        toolbarLp.topMargin = dp(SettingsStyle.TOOLBAR_TOP);
        area.addView(toolbar, toolbarLp);

        ScrollView scroll = new ScrollView(context);
        LinearLayout body = new LinearLayout(context);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(SettingsStyle.CONTENT_SIDE), 0, dp(SettingsStyle.CONTENT_SIDE), dp(SettingsStyle.CONTENT_SIDE));
        scroll.addView(body);
        if (open == null) {
            TextView none = label(context, "Nothing in this category yet in this build.", SettingsStyle.BODY1, false);
            none.setTextColor(theme.textMuted);
            body.addView(none);
        } else {
            body.addView(open.section.createView(context, host));
            ThemeApply.apply(body, theme);
        }
        FrameLayout.LayoutParams scrollLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        scrollLp.topMargin = dp(SettingsStyle.CONTENT_TOP);
        area.addView(scroll, scrollLp);
        return area;
    }

    // ---- Helpers ----

    private void save() {
        SharedPreferences.Editor edit = Storage.prefs(root.getContext(), PREFS).edit();
        if (reopen.path == null) edit.remove(KEY_PATH).remove(KEY_AT);
        else edit.putString(KEY_PATH, reopen.path).putLong(KEY_AT, reopen.at);
        edit.apply();
    }

    private TextView label(Context context, String text, int sp, boolean bold) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        view.setTextColor(theme.text);
        if (bold) view.setTypeface(Typeface.DEFAULT_BOLD);
        return view;
    }

    private LinearLayout.LayoutParams rowParams() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(SettingsStyle.ROW_MARGIN);
        return lp;
    }

    private GradientDrawable round(int color, int cornerDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(cornerDp));
        return d;
    }

    private int dp(int value) {
        return Math.round(value * root.getResources().getDisplayMetrics().density);
    }

    /** The storage tile's line: free space on /data, as stock's tile shows. */
    private static String freeSpace(Context context) {
        try {
            StatFs fs = new StatFs("/data");
            return Formatter.formatShortFileSize(context, fs.getAvailableBytes()) + " free";
        } catch (RuntimeException e) {
            return "";
        }
    }

    @Override public void onAppsChanged(List<AppEntry> apps) {}
}
