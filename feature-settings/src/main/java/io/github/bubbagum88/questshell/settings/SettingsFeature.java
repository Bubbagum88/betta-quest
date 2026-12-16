package io.github.bubbagum88.questshell.settings;

import android.content.Context;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import io.github.bubbagum88.questshell.core.AppEntry;
import io.github.bubbagum88.questshell.core.Route;
import io.github.bubbagum88.questshell.core.ShellFeature;
import io.github.bubbagum88.questshell.core.ShellHost;

import java.util.List;

/**
 * Quest Settings, laid out as spec 08: home (a search box, then one button
 * per page in stock order), a page (its sections one under another), and a
 * Back button that goes up one level. Sections are those of specs 05, 06
 * and 10, each on the page spec 08 puts it on. Every page is on home; one
 * with no sections yet says so. Settings opens in its own panel, not in
 * dialogs.
 */
public final class SettingsFeature implements ShellFeature {
    /** Betta's own sections, on spec 08's pages. */
    private static SettingsPages<SettingsSection> ownSections() {
        return new SettingsPages<SettingsSection>()
            .add("network", "adb", "Wireless adb", new AdbSection(), "adb", "debugging", "port", "wifi")
            .add("bluetooth", "controllers", "Controllers", new PairingSection(), "pair", "touch", "controller")
            .add("controllers", "mapping", "Button remapping", new ButtonMappingSection(),
                    "remap", "buttons", "swap", "accessibility", "controller", "trigger", "grip")
            .add("display", "brightness", "Brightness (test)", new BrightnessSection(), "screen", "brightness")
            .add("display", "backlight", "Backlight", new HelperSections.Backlight(), "persistence", "screen")
            .add("display", "stereo", "3D", new StereoSection(), "3d", "stereo", "depth")
            .add("display", "homes", "Homes", new HomesSection(), "home", "environment", "room", "dome", "scene")
            .add("display", "appearance", "Appearance", new AppearanceSection(), "theme", "layout", "colour", "color", "skin")
            .add("apps", "android", "Android settings", new AndroidPagesSection(),
                    "apps", "permissions", "developer", "android")
            .add("apps", "manage", "Manage apps", new AppsSection(),
                    "app info", "permissions", "force stop", "clear data", "uninstall", "remove", "version", "size")
            .add("apps", "names", "Hide and rename apps", new AppNamesSection(),
                    "hide", "hidden", "rename", "name", "label")
            .add("sound", "notifications", "Notifications", new NotificationsSection(),
                    "notification", "toast", "alert", "sound", "mute")
            .add("storage", "storage", "Storage", new StorageSection(), "space", "free", "size")
            .add("telemetry", "meta", "Telemetry", new TelemetrySection(), "privacy", "analytics", "logging")
            .add("customization", "pins", "Pinned apps", new PinsSection(), "pin", "dock", "order", "favourite")
            .add("customization", "led", "Status LED", new HelperSections.Led(), "led", "light", "colour", "color")
            .add("display", "fan", "Fan", new HelperSections.Fan(), "fan", "cooling", "temperature", "rpm")
            .add("backup", "settings-file", "Export and import", new BackupSection(),
                    "export", "import", "backup", "restore", "file", "settings")
            .add("system", "about", "About", new AboutSection(), "version", "build", "lineage", "android", "model", "software")
            .add("apps", "rootaccess", "Root access", new HelperSections.RootAccess(), "root", "adb", "developer", "su");
    }

    /**
     * Betta's sections plus QuestEnhancer's tweaks (its catalog, one section
     * each on the page for its area), so QE's fixes live in Settings too.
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

    private SettingsPages<SettingsSection> pages;

    private ShellHost host;
    private LinearLayout root;
    private LinearLayout content;
    private Button back;
    private SettingsPages.Page<SettingsSection> openPage;
    /** A link that came before the view was built. */
    private String pendingPath;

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
        pages = build(context);
        root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        back = new Button(context);
        back.setAllCaps(false);
        back.setText("‹ Back");
        back.setOnClickListener(v -> back());
        root.addView(back, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        ScrollView scroll = new ScrollView(context);
        content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        showHome(context, "");
        if (pendingPath != null) openPath(pendingPath);
        pendingPath = null;
        return root;
    }

    /** {@code systemux://settings/<page>/<section>} opens that page at that section (spec 08). */
    @Override
    public void onLink(Route route) {
        if (!"settings".equals(route.destination()) || route.path().isEmpty()) return;
        if (root == null) pendingPath = route.path();
        else openPath(route.path());
    }

    private void openPath(String path) {
        SettingsPages.Entry<SettingsSection> entry = pages.find(path);
        if (entry != null) showPage(root.getContext(), entry.page, entry);
    }

    /** Back goes up one level: a page to home. On home it does nothing. */
    private void back() {
        if (openPage != null) showHome(root.getContext(), "");
    }

    private void showHome(Context context, String query) {
        openPage = null;
        back.setVisibility(View.GONE);
        content.removeAllViews();
        EditText search = new EditText(context);
        search.setHint("Search settings");
        search.setSingleLine(true);
        search.setImeOptions(EditorInfo.IME_ACTION_GO);
        search.setText(query);
        content.addView(search);
        LinearLayout below = new LinearLayout(context);
        below.setOrientation(LinearLayout.VERTICAL);
        content.addView(below);
        fillHome(context, below, query);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                fillHome(context, below, s.toString());
            }
        });
        // Enter (or the keyboard's Go) opens the first result (spec 08).
        search.setOnEditorActionListener((v, action, event) -> {
            boolean enter = action == EditorInfo.IME_ACTION_GO
                    || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                        && event.getAction() == KeyEvent.ACTION_UP);
            if (!enter) return false;
            List<SettingsPages.Entry<SettingsSection>> results = pages.search(v.getText().toString());
            if (!results.isEmpty()) showPage(context, results.get(0).page, results.get(0));
            return true;
        });
    }

    private void fillHome(Context context, LinearLayout box, String query) {
        box.removeAllViews();
        if (query.trim().isEmpty()) {
            for (SettingsPages.Page<SettingsSection> page : pages.home()) {
                box.addView(button(context, page.title, v -> showPage(context, page, null)));
            }
            return;
        }
        List<SettingsPages.Entry<SettingsSection>> results = pages.search(query);
        if (results.isEmpty()) {
            box.addView(text(context, "No settings match \"" + query.trim() + "\"."));
            return;
        }
        for (SettingsPages.Entry<SettingsSection> entry : results) {
            box.addView(button(context, entry.path(), v -> showPage(context, entry.page, entry)));
        }
    }

    /** Opens {@code page}, scrolled to {@code at} when it is one of its sections. */
    private void showPage(Context context, SettingsPages.Page<SettingsSection> page,
                          SettingsPages.Entry<SettingsSection> at) {
        openPage = page;
        back.setVisibility(View.VISIBLE);
        content.removeAllViews();
        TextView heading = text(context, page.title);
        heading.setTextSize(22);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        content.addView(heading);
        View target = null;
        if (page.entries.isEmpty()) {
            content.addView(text(context, "Nothing on this page yet in this build."));
        }
        for (SettingsPages.Entry<SettingsSection> entry : page.entries) {
            TextView title = text(context, entry.title);
            title.setTextSize(18);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            content.addView(title);
            content.addView(entry.section.createView(context, host));
            if (entry == at) target = title;
        }
        View scrollTo = target;
        ScrollView scroll = (ScrollView) content.getParent();
        scroll.post(() -> scroll.scrollTo(0, scrollTo == null ? 0 : scrollTo.getTop()));
    }

    private static Button button(Context context, String label, View.OnClickListener click) {
        Button button = new Button(context);
        button.setText(label);
        button.setAllCaps(false);
        button.setOnClickListener(click);
        return button;
    }

    private static TextView text(Context context, String value) {
        TextView view = new TextView(context);
        view.setText(value);
        int pad = Math.round(8 * context.getResources().getDisplayMetrics().density);
        view.setPadding(pad, pad, pad, pad / 2);
        return view;
    }

    @Override public void onAppsChanged(List<AppEntry> apps) {}
}
