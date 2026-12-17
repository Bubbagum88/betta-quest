package io.github.bubbagum88.questshell.library;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import io.github.bubbagum88.questshell.core.AppEntry;
import io.github.bubbagum88.questshell.core.Dialogs;
import io.github.bubbagum88.questshell.core.LibraryPrefs;
import io.github.bubbagum88.questshell.core.MetaShell;
import io.github.bubbagum88.questshell.core.ShellFeature;
import io.github.bubbagum88.questshell.core.ShellHost;
import io.github.bubbagum88.questshell.core.LibraryPrefs;
import io.github.bubbagum88.questshell.core.Storage;
import io.github.bubbagum88.questshell.library.LibraryQuery.Filter;
import io.github.bubbagum88.questshell.library.LibraryQuery.Sort;

import java.util.ArrayList;
import java.util.List;

/**
 * Every launchable app in a grid, with search, filter and sort (spec 01), plus
 * the connections that complete it (spec 15): a "new" mark kept in Betta's own
 * storage (never OCMS), and a per-app menu — open, pin, app info, uninstall —
 * that only ever talks to Android, so a tap can never fail for want of a Meta
 * account.
 *
 * <p>Draws its own tiles and menu rather than the shared {@code Tiles}/
 * {@code AppMenu} helpers, so it no longer depends on the Lightning-derived
 * core pieces being folded into Settings.
 */
public final class LibraryFeature implements ShellFeature {
    private static final String PREFS = "library";
    private static final String KEY_SORT = "sort";
    private static final String KEY_FILTER = "filter";
    private static final int ACCENT = 0xFF4C8BF5;

    private final List<AppEntry> all = new ArrayList<>();
    private final List<AppEntry> shown = new ArrayList<>();
    private SharedPreferences prefs;
    private LibrarySeen seen;
    private ShellHost host;
    private Sort sort = Sort.DEFAULT;
    private Filter filter = Filter.ALL;
    private String search = "";
    private BaseAdapter adapter;
    private TextView empty;

    @Override public io.github.bubbagum88.questshell.core.Slot slot() { return io.github.bubbagum88.questshell.core.Slot.LIBRARY; }
    @Override public String title() { return "Library"; }

    @Override public boolean fillsSpace() { return true; }

    @Override
    public View createView(ShellHost host, ViewGroup parent) {
        this.host = host;
        Context context = parent.getContext();
        prefs = Storage.prefs(context, PREFS);
        seen = new LibrarySeen(context);
        sort = enumOr(Sort.class, LibraryPrefs.resolve(prefs.getString(KEY_SORT, null),
                prefs.getString(LibraryPrefs.KEY_DEFAULT_SORT, null), null), Sort.DEFAULT);
        filter = enumOr(Filter.class, LibraryPrefs.resolve(prefs.getString(KEY_FILTER, null),
                prefs.getString(LibraryPrefs.KEY_DEFAULT_FILTER, null), null), Filter.ALL);
        float density = context.getResources().getDisplayMetrics().density;

        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);

        LinearLayout bar = new LinearLayout(context);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        EditText searchBox = new EditText(context);
        searchBox.setHint("Search");
        searchBox.setSingleLine(true);
        searchBox.setTextColor(context.getColor(io.github.bubbagum88.questshell.core.R.color.vr_text_primary));
        searchBox.setHintTextColor(context.getColor(io.github.bubbagum88.questshell.core.R.color.vr_text_secondary));
        searchBox.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                search = s.toString();
                update();
            }
        });
        // Enter (or the keyboard's Go) opens the first app shown, as in Lightning Launcher.
        searchBox.setImeOptions(EditorInfo.IME_ACTION_GO);
        searchBox.setOnEditorActionListener((v, actionId, event) -> {
            boolean enter = actionId == EditorInfo.IME_ACTION_GO
                    || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                        && event.getAction() == KeyEvent.ACTION_DOWN);
            if (!enter) return false;
            if (!shown.isEmpty()) open(shown.get(0));
            return true;
        });
        bar.addView(searchBox, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(spinner(context, Filter.values(), filter.ordinal(), i -> {
            filter = Filter.values()[i];
            prefs.edit().putString(KEY_FILTER, filter.name()).apply();
            update();
        }));
        bar.addView(spinner(context, Sort.values(), sort.ordinal(), i -> {
            sort = Sort.values()[i];
            prefs.edit().putString(KEY_SORT, sort.name()).apply();
            update();
        }));
        // On stock Quest firmware, Meta's own Library stays one click away (spec 04).
        if (MetaShell.available(context)) {
            Button meta = new Button(context);
            meta.setText("Meta's Library");
            meta.setAllCaps(false);
            meta.setOnClickListener(v -> {
                if (!MetaShell.open(context, MetaShell.LIBRARY)) {
                    Toast.makeText(context, "Couldn't open Meta's Library", Toast.LENGTH_LONG).show();
                }
            });
            bar.addView(meta);
        }
        root.addView(bar);

        empty = new TextView(context);
        empty.setTextColor(context.getColor(io.github.bubbagum88.questshell.core.R.color.vr_text_secondary));
        empty.setVisibility(View.GONE);
        root.addView(empty);

        GridView grid = new GridView(context);
        grid.setColumnWidth(Math.round(120 * density));
        grid.setNumColumns(GridView.AUTO_FIT);
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setVerticalSpacing(Math.round(8 * density));
        adapter = new BaseAdapter() {
            @Override public int getCount() { return shown.size(); }
            @Override public Object getItem(int position) { return shown.get(position); }
            @Override public long getItemId(int position) { return position; }
            @Override public View getView(int position, View convertView, ViewGroup p) {
                return tile(p.getContext(), shown.get(position));
            }
        };
        grid.setAdapter(adapter);
        grid.setOnItemClickListener((p, view, position, id) -> open(shown.get(position)));
        grid.setOnItemLongClickListener((p, view, position, id) -> {
            host.showAppMenu(view, shown.get(position));
            return true;
        });
        root.addView(grid, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return root;
    }

    @Override
    public void onAppsChanged(List<AppEntry> apps) {
        all.clear();
        all.addAll(apps);
        // First load: mark the apps present now as seen, so the "new" dot shows
        // only for apps installed afterwards (never for the whole list at once).
        if (seen != null && !seen.hasBaseline()) {
            List<String> packages = new ArrayList<>();
            for (AppEntry app : apps) packages.add(app.packageName);
            seen.setBaseline(packages);
        }
        update();
    }

    /** Opens an app and clears its "new" mark. */
    private void open(AppEntry app) {
        if (seen != null) seen.markSeen(app.packageName);
        host.launch(app);
        update();
    }

    private void update() {
        if (adapter == null) return;
        shown.clear();
        shown.addAll(LibraryQuery.apply(all, filter, sort, search));
        adapter.notifyDataSetChanged();
        boolean searching = !search.trim().isEmpty();
        empty.setText(searching ? "No app name contains \"" + search.trim() + "\"." : "No apps here.");
        empty.setVisibility(shown.isEmpty() && !all.isEmpty() ? View.VISIBLE : View.GONE);
    }

    /** One grid tile: icon, name, VR/2D, and a dot when the app is new. */
    private View tile(Context context, AppEntry app) {
        float density = context.getResources().getDisplayMetrics().density;
        FrameLayout wrap = new FrameLayout(context);
        wrap.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout col = new LinearLayout(context);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        int pad = Math.round(8 * density);
        col.setPadding(pad, pad, pad, pad);

        ImageView icon = new ImageView(context);
        icon.setImageDrawable(app.icon);
        int iconPx = Math.round(64 * density);
        col.addView(icon, new LinearLayout.LayoutParams(iconPx, iconPx));

        TextView label = new TextView(context);
        label.setText(app.label);
        label.setTextColor(context.getColor(io.github.bubbagum88.questshell.core.R.color.vr_text_primary));
        label.setGravity(Gravity.CENTER);
        label.setMaxLines(1);
        label.setEllipsize(TextUtils.TruncateAt.END);
        label.setPadding(0, Math.round(4 * density), 0, 0);
        col.addView(label);

        TextView kind = new TextView(context);
        // App lock (spec 52): a locked app says so under its name.
        boolean locked = new io.github.bubbagum88.questshell.core.AppLock(context).isLocked(app.packageName);
        kind.setText((app.vr ? "VR" : "2D") + (locked ? " \u00B7 Locked" : ""));
        kind.setTextColor(context.getColor(io.github.bubbagum88.questshell.core.R.color.vr_text_secondary));
        kind.setTextSize(11);
        kind.setGravity(Gravity.CENTER);
        col.addView(kind);

        wrap.addView(col, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        boolean isNew = seen != null && seen.unseen(app.packageName);
        if (isNew) {
            View dot = new View(context);
            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor(ACCENT);
            dot.setBackground(circle);
            int dotPx = Math.round(10 * density);
            int margin = Math.round(6 * density);
            FrameLayout.LayoutParams dotParams = new FrameLayout.LayoutParams(dotPx, dotPx);
            dotParams.gravity = Gravity.TOP | Gravity.END;
            dotParams.topMargin = margin;
            dotParams.rightMargin = margin;
            wrap.addView(dot, dotParams);
        }

        wrap.setContentDescription(app.label + (locked ? ", locked" : "") + (isNew ? ", new" : ""));
        return wrap;
    }

    /** The per-app menu (spec 15): everything here talks only to Android. */
    private void showDetails(AppEntry app) {
        Context context = host.context();
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(16 * context.getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad, pad, pad);

        TextView version = new TextView(context);
        version.setText(app.versionName != null ? "Version " + app.versionName : app.packageName);
        version.setTextColor(context.getColor(io.github.bubbagum88.questshell.core.R.color.vr_text_secondary));
        box.addView(version);

        AlertDialog dialog = new AlertDialog.Builder(context)
                .setTitle(app.label)
                .setView(box)
                .setNegativeButton("Close", null)
                .create();

        box.addView(action(context, "Open", v -> { dialog.dismiss(); open(app); }));

        boolean pinned = host.pins().contains(app.packageName);
        box.addView(action(context, pinned ? "Unpin" : "Pin", v -> {
            dialog.dismiss();
            if (pinned) host.pins().remove(app.packageName);
            else host.pins().add(app.packageName);
            host.refresh();
        }));

        box.addView(action(context, "App info", v -> {
            dialog.dismiss();
            host.startSystemActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", app.packageName, null)));
        }));

        // System apps can't be uninstalled; the prompt is Android's own.
        if (!app.system) {
            box.addView(action(context, "Uninstall", v -> {
                dialog.dismiss();
                host.startSystemActivity(new Intent(Intent.ACTION_DELETE,
                        Uri.fromParts("package", app.packageName, null)));
            }));
        }

        Dialogs.show(context, dialog);
    }

    private interface OnClick { void clicked(View v); }

    private static Button action(Context context, String text, OnClick onClick) {
        Button button = new Button(context);
        button.setText(text);
        button.setAllCaps(false);
        button.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        button.setOnClickListener(onClick::clicked);
        return button;
    }

    private interface OnPick { void picked(int index); }

    private static <E extends Enum<E>> Spinner spinner(Context context, E[] values, int selected, OnPick onPick) {
        List<String> labels = new ArrayList<>();
        for (E v : values) labels.add(v instanceof Sort ? ((Sort) v).label : ((Filter) v).label);
        Spinner spinner = new Spinner(context);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(context, android.R.layout.simple_spinner_item, labels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setSelection(selected, false);
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                onPick.picked(position);
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
        return spinner;
    }

    private static <E extends Enum<E>> E enumOr(Class<E> type, String name, E fallback) {
        if (name == null) return fallback;
        try {
            return Enum.valueOf(type, name);
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }
}
