package io.github.bubbagum88.questshell.settings;

import android.content.ContentResolver;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Environment;
import android.os.StatFs;
import android.os.UserManager;
import android.provider.MediaStore;
import android.text.format.Formatter;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;

import io.github.bubbagum88.questshell.core.AppCommands;
import io.github.bubbagum88.questshell.core.AppDetails;
import io.github.bubbagum88.questshell.core.Theme;
import io.github.bubbagum88.questshell.core.Themes;
import io.github.bubbagum88.questshell.core.Usage;

import java.io.File;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Free and used space, and the apps the user installed (spec 05). The top follows the stock storage
 * page's order (port map settings-classes.md, storage rows): a "free of" line against the
 * headset's nominal size, a 16 dp meter of what fills it, and a legend of the coloured
 * parts. Betta counts apps and, when it may read shared storage, pictures, videos and
 * downloads; the rest of the used space is not split out (stock does the same with what
 * it cannot name).
 */
final class StorageSection implements SettingsSection {
    @Override public String title() { return "Storage"; }

    @Override
    public View createView(Context context) {
        LinearLayout box = Ui.column(context);
        StatFs stat = new StatFs(Environment.getDataDirectory().getPath());
        long partition = stat.getTotalBytes();
        long free = stat.getAvailableBytes();
        box.addView(Ui.text(context, Formatter.formatShortFileSize(context, free) + " free of "
                + Formatter.formatShortFileSize(context, StorageMeter.headsetSize(partition))
                + " (" + SettingsText.percentOf(free, partition) + "% of the data partition free)"));

        Theme theme = Themes.current(context);
        MeterView meter = new MeterView(context, theme.tileBg);
        LinearLayout.LayoutParams meterLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(context, StorageMeter.BAR_HEIGHT));
        meterLp.topMargin = Ui.dp(context, 4);
        meterLp.bottomMargin = Ui.dp(context, 4);
        box.addView(meter, meterLp);
        LinearLayout legend = new LinearLayout(context);
        legend.setOrientation(LinearLayout.VERTICAL);
        box.addView(legend);
        boolean manyUsers = manyUsers(context);
        showParts(context, meter, legend,
                StorageMeter.parts(new EnumMap<>(StorageMeter.Kind.class), partition, free, manyUsers));

        box.addView(cacheButton(context, box));

        // Per-app sizes take a query each: count them off the main thread.
        LinearLayout manage = new LinearLayout(context);
        manage.setOrientation(LinearLayout.VERTICAL);
        manage.addView(Ui.text(context, "Counting app sizes..."));
        box.addView(manage);
        Context app = context.getApplicationContext();
        new Thread(() -> {
            Map<StorageMeter.Kind, Long> counted = new EnumMap<>(StorageMeter.Kind.class);
            List<StorageSort.Item> apps = userApps(app, counted);
            countMedia(app, counted);
            List<StorageMeter.Part> parts = StorageMeter.parts(counted, partition, free, manyUsers);
            manage.post(() -> {
                showParts(context, meter, legend, parts);
                new Manage(context, manage, apps).show();
            });
        }, "storage").start();
        return box;
    }

    /**
     * "Manage storage", stock's list under the meter: a Show choice (apps, videos, pictures,
     * downloads), a Sort choice, one row per item with "size - date" and a select box, and
     * while any are selected a bar to remove them. Apps go through Betta's root helper
     * (it refuses system packages and Betta); files are deleted through the media index.
     * Removing asks first, in place (Settings is a panel, dialogs can't be seen there).
     */
    private static final class Manage {
        private final Context context;
        private final LinearLayout view;
        private final Map<StorageKinds.Kind, List<StorageSort.Item>> items = new EnumMap<>(StorageKinds.Kind.class);
        private final Set<String> selected = new LinkedHashSet<>();
        private StorageKinds.Kind kind = StorageKinds.DEFAULT;
        private StorageSort.Order order = StorageSort.DEFAULT;

        Manage(Context context, LinearLayout view, List<StorageSort.Item> apps) {
            this.context = context;
            this.view = view;
            items.put(StorageKinds.Kind.APPS, apps);
        }

        void show() {
            view.removeAllViews();
            android.widget.TextView heading = Ui.text(context, "Manage storage");
            heading.setTextIsSelectable(false);
            heading.setTextSize(TypedValue.COMPLEX_UNIT_SP, Ui.ROW_TEXT_SP);
            view.addView(heading);

            StorageKinds.Kind[] kinds = StorageKinds.Kind.values();
            RootOptions.Option[] shown = new RootOptions.Option[kinds.length];
            for (int i = 0; i < kinds.length; i++) shown[i] = new RootOptions.Option(kinds[i].label, kinds[i].name());
            view.addView(Ui.choice(context, "Show", shown, kind.ordinal(), picked -> {
                kind = StorageKinds.Kind.of(picked);
                selected.clear(); // stock clears the selection when the filter changes
                show();
            }));
            StorageSort.Order[] orders = StorageSort.Order.values();
            RootOptions.Option[] options = new RootOptions.Option[orders.length];
            for (int i = 0; i < orders.length; i++) options[i] = new RootOptions.Option(orders[i].label, orders[i].name());
            view.addView(Ui.choice(context, "Sort", options, order.ordinal(), picked -> {
                order = StorageSort.Order.of(picked);
                show();
            }));

            List<StorageSort.Item> list = items.get(kind);
            if (list == null) {
                view.addView(Ui.text(context, "Reading " + kind.label.toLowerCase(Locale.ROOT) + "..."));
                StorageKinds.Kind loading = kind;
                Context app = context.getApplicationContext();
                new Thread(() -> {
                    List<StorageSort.Item> found = media(app, loading);
                    view.post(() -> {
                        items.put(loading, found);
                        if (kind == loading) show();
                    });
                }, "storage-media").start();
                return;
            }
            if (!selected.isEmpty()) view.addView(selectionBar());
            if (list.isEmpty()) {
                view.addView(Ui.text(context, kind.empty));
                return;
            }
            Locale locale = context.getResources().getConfiguration().getLocales().get(0);
            java.text.DateFormat dates = new java.text.SimpleDateFormat(
                    android.text.format.DateFormat.getBestDateTimePattern(locale, "yyyyMMdd"), locale);
            for (StorageSort.Item item : StorageSort.sorted(list, order, locale)) {
                CheckBox row = new CheckBox(context);
                row.setText(item.label + "\n" + StorageSort.detail(
                        Formatter.formatShortFileSize(context, item.bytes),
                        dates.format(new java.util.Date(item.lastUsed)), item.lastUsed));
                row.setTextColor(Themes.current(context).text);
                row.setTextSize(TypedValue.COMPLEX_UNIT_SP, Ui.ROW_TEXT_SP);
                row.setMinHeight(Ui.dp(context, Ui.ROW_MIN_HEIGHT));
                row.setChecked(selected.contains(item.packageName));
                row.setOnCheckedChangeListener((v, on) -> {
                    boolean changed = on ? selected.add(item.packageName) : selected.remove(item.packageName);
                    if (changed) show();
                });
                view.addView(row);
            }
        }

        private View selectionBar() {
            LinearLayout bar = new LinearLayout(context);
            bar.setGravity(Gravity.CENTER_VERTICAL);
            android.widget.TextView count = Ui.text(context, selected.size() + " selected");
            count.setTextIsSelectable(false);
            bar.addView(count, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            Button clear = new Button(context);
            clear.setText("Clear");
            clear.setOnClickListener(v -> {
                selected.clear();
                show();
            });
            bar.addView(clear);
            Button remove = new Button(context);
            remove.setText(kind.action);
            remove.setOnClickListener(v -> {
                bar.removeAllViews();
                LinearLayout ask = Ui.column(context);
                ask.addView(Ui.text(context, StorageKinds.confirm(kind, selected.size())));
                Button yes = new Button(context);
                yes.setText(kind.action);
                yes.setOnClickListener(w -> removeAll(ask));
                Button no = new Button(context);
                no.setText("Cancel");
                no.setOnClickListener(w -> show());
                ask.addView(yes);
                ask.addView(no);
                bar.addView(ask, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            });
            bar.addView(remove);
            return bar;
        }

        private void removeAll(LinearLayout ask) {
            ask.removeAllViews();
            ask.addView(Ui.text(context, kind == StorageKinds.Kind.APPS ? "Uninstalling..." : "Deleting..."));
            List<String> ids = new ArrayList<>(selected);
            StorageKinds.Kind removing = kind;
            Context app = context.getApplicationContext();
            new Thread(() -> {
                List<String> failed = new ArrayList<>();
                List<String> gone = new ArrayList<>();
                for (String id : ids) {
                    String why = removing == StorageKinds.Kind.APPS ? uninstall(app, id) : delete(app, id);
                    if (why == null) gone.add(id); else failed.add(id + ": " + why);
                }
                view.post(() -> {
                    List<StorageSort.Item> left = new ArrayList<>();
                    for (StorageSort.Item item : items.get(removing)) {
                        if (!gone.contains(item.packageName)) left.add(item);
                    }
                    items.put(removing, left);
                    selected.clear();
                    show();
                    if (!failed.isEmpty()) {
                        view.addView(Ui.text(context, "Not removed:\n" + String.join("\n", failed)), 1);
                    }
                });
            }, "storage-remove").start();
        }
    }

    /** Null when the helper uninstalled {@code pkg}, else why not. */
    private static String uninstall(Context context, String pkg) {
        String answer;
        try {
            answer = io.github.bubbagum88.questshell.core.Helper.request(context, AppCommands.uninstall(pkg));
        } catch (IllegalArgumentException refused) {
            return refused.getMessage();
        }
        return answer != null && answer.startsWith("ok") ? null
                : answer == null ? "Betta's root helper didn't answer" : answer;
    }

    /** Null when the media index deleted the file at content URI {@code id}, else why not. */
    private static String delete(Context context, String id) {
        try {
            int rows = context.getContentResolver().delete(Uri.parse(id), null, null);
            return rows > 0 ? null : "not found";
        } catch (RuntimeException e) {
            return e.getClass().getSimpleName() + ": " + e.getMessage();
        }
    }

    /** One kind of file from the media index, newest first; id is the file's content URI. */
    private static List<StorageSort.Item> media(Context context, StorageKinds.Kind kind) {
        Uri base;
        switch (kind) {
            case VIDEOS: base = MediaStore.Video.Media.EXTERNAL_CONTENT_URI; break;
            case PICTURES: base = MediaStore.Images.Media.EXTERNAL_CONTENT_URI; break;
            case DOWNLOADS: base = MediaStore.Downloads.EXTERNAL_CONTENT_URI; break;
            default: return new ArrayList<>();
        }
        List<StorageSort.Item> out = new ArrayList<>();
        String[] columns = {MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.DATE_MODIFIED};
        try (Cursor c = context.getContentResolver().query(base, columns, null, null, null)) {
            if (c == null) return out;
            while (c.moveToNext()) {
                String name = c.getString(1);
                out.add(new StorageSort.Item(
                        android.content.ContentUris.withAppendedId(base, c.getLong(0)).toString(),
                        name == null ? "(no name)" : name, c.getLong(2),
                        StorageKinds.modifiedMillis(c.getLong(3))));
            }
        } catch (RuntimeException e) {
            android.util.Log.i("BettaStorage", "media list not readable: " + base + " " + e);
        }
        return out;
    }

    private static void showParts(Context context, MeterView meter, LinearLayout legend,
                                  List<StorageMeter.Part> parts) {
        meter.setParts(parts);
        legend.removeAllViews();
        LinearLayout row = null;
        int inRow = 0;
        for (StorageMeter.Part part : parts) {
            if (part.kind == StorageMeter.Kind.FREE || part.bytes == 0) continue;
            // Stock wraps the legend; three per line fits the content column.
            if (row == null || inRow == 3) {
                row = new LinearLayout(context);
                row.setGravity(Gravity.CENTER_VERTICAL);
                legend.addView(row);
                inRow = 0;
            }
            View dot = new View(context);
            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor(part.kind.color);
            dot.setBackground(circle);
            int d = Ui.dp(context, StorageMeter.DOT);
            row.addView(dot, new LinearLayout.LayoutParams(d, d));
            android.widget.TextView name = new android.widget.TextView(context);
            name.setText(part.kind.label + "  " + Formatter.formatShortFileSize(context, part.bytes));
            name.setTextColor(Themes.current(context).textMuted);
            name.setTextSize(TypedValue.COMPLEX_UNIT_SP, SettingsStyle.BODY2);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMarginStart(Ui.dp(context, 4));
            lp.setMarginEnd(Ui.dp(context, StorageMeter.LEGEND_GAP));
            row.addView(name, lp);
            inRow++;
        }
    }

    private static boolean manyUsers(Context context) {
        try {
            UserManager users = context.getSystemService(UserManager.class);
            return users != null && users.getUserProfiles().size() > 1;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Pictures, videos and downloads from the media index; skipped if Betta may not read it. */
    private static void countMedia(Context context, Map<StorageMeter.Kind, Long> counted) {
        ContentResolver resolver = context.getContentResolver();
        counted.put(StorageMeter.Kind.PICTURES, sum(resolver, MediaStore.Images.Media.EXTERNAL_CONTENT_URI));
        counted.put(StorageMeter.Kind.VIDEOS, sum(resolver, MediaStore.Video.Media.EXTERNAL_CONTENT_URI));
        counted.put(StorageMeter.Kind.DOWNLOADS, sum(resolver, MediaStore.Downloads.EXTERNAL_CONTENT_URI));
    }

    private static long sum(ContentResolver resolver, Uri uri) {
        long total = 0;
        try (Cursor c = resolver.query(uri, new String[]{MediaStore.MediaColumns.SIZE}, null, null, null)) {
            if (c == null) return 0;
            while (c.moveToNext()) total += c.getLong(0);
        } catch (RuntimeException e) {
            android.util.Log.i("BettaStorage", "media sizes not readable: " + uri + " " + e);
            return 0;
        }
        return total;
    }

    /**
     * The meter: one rectangle per part, 1 dp apart, the bar's two ends rounded 4 dp; free
     * space in the theme's empty-track colour. Widths from {@link StorageMeter#widths}.
     */
    static final class MeterView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clip = new Path();
        private final RectF rect = new RectF();
        private final int freeColor;
        private List<StorageMeter.Part> parts = java.util.Collections.emptyList();

        MeterView(Context context, int freeColor) {
            super(context);
            this.freeColor = freeColor;
        }

        void setParts(List<StorageMeter.Part> parts) {
            this.parts = parts;
            StringBuilder said = new StringBuilder("Storage: ");
            for (StorageMeter.Part p : parts) {
                said.append(p.kind.label).append(' ')
                        .append(Formatter.formatShortFileSize(getContext(), p.bytes)).append(", ");
            }
            setContentDescription(said.toString());
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            if (parts.isEmpty()) return;
            float density = getResources().getDisplayMetrics().density;
            int gap = Math.round(StorageMeter.GAP * density);
            int width = getWidth() - gap * (parts.size() - 1);
            int[] widths = StorageMeter.widths(parts, Math.max(width, 0));
            float r = StorageMeter.END_RADIUS * density;
            clip.reset();
            rect.set(0, 0, getWidth(), getHeight());
            clip.addRoundRect(rect, r, r, Path.Direction.CW);
            canvas.save();
            canvas.clipPath(clip);
            float x = 0;
            for (int i = 0; i < parts.size(); i++) {
                StorageMeter.Part p = parts.get(i);
                paint.setColor(p.kind == StorageMeter.Kind.FREE ? freeColor : p.kind.color);
                float right = i == parts.size() - 1 ? getWidth() : x + widths[i];
                canvas.drawRect(x, 0, right, getHeight(), paint);
                x = right + gap;
            }
            canvas.restore();
        }
    }

    /** "Clear all app caches": one tap to ask, one to confirm, then reports the space freed. */
    private static View cacheButton(Context context, LinearLayout box) {
        android.widget.Button button = new android.widget.Button(context);
        button.setText("Clear all app caches");
        button.setOnClickListener(v -> {
            button.setText("Tap again to clear every app's cache");
            button.setOnClickListener(w -> {
                button.setEnabled(false);
                button.setText("Clearing...");
                Context app = context.getApplicationContext();
                long before = freeNow();
                new Thread(() -> {
                    String answer = io.github.bubbagum88.questshell.core.Helper.request(app, "storage trim");
                    long freed = SettingsText.freedBytes(before, freeNow());
                    String msg = answer != null && answer.startsWith("ok")
                            ? "Freed " + Formatter.formatShortFileSize(app, freed)
                            : "Could not clear caches: " + answer;
                    button.post(() -> { button.setText(msg); button.setEnabled(true); });
                }, "trim").start();
            });
        });
        return button;
    }

    private static long freeNow() {
        return new StatFs(Environment.getDataDirectory().getPath()).getAvailableBytes();
    }

    /** The apps the user installed, with sizes (app, data and cache when Betta has usage access). */
    private static List<StorageSort.Item> userApps(Context context, Map<StorageMeter.Kind, Long> counted) {
        boolean usage = Usage.hasAccess(context);
        Map<String, Long> lastUsed = usage ? Usage.lastUsed(context) : new HashMap<>();
        PackageManager pm = context.getPackageManager();
        List<StorageSort.Item> apps = new ArrayList<>();
        for (ApplicationInfo info : pm.getInstalledApplications(0)) {
            // Stock lists and counts what the user installed, not the system's own apps.
            if ((info.flags & ApplicationInfo.FLAG_SYSTEM) != 0) continue;
            if (info.packageName.equals(context.getPackageName())) continue;
            long bytes = usage ? AppDetails.totalBytes(context, info.packageName) : -1;
            if (bytes < 0) bytes = new File(info.sourceDir).length();
            counted.merge(StorageMeter.Kind.APPS, bytes, Long::sum);
            Long used = lastUsed.get(info.packageName);
            apps.add(new StorageSort.Item(info.packageName, String.valueOf(info.loadLabel(pm)), bytes,
                    used == null ? 0 : used));
        }
        return apps;
    }
}
