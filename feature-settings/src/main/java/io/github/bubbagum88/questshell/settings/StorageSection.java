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
import android.widget.LinearLayout;

import io.github.bubbagum88.questshell.core.AppDetails;
import io.github.bubbagum88.questshell.core.Theme;
import io.github.bubbagum88.questshell.core.Themes;
import io.github.bubbagum88.questshell.core.Usage;

import java.io.File;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Free and used space, and the biggest apps (spec 05). The top follows the stock storage
 * page's order (port map settings-classes.md, storage rows): a "free of" line against the
 * headset's nominal size, a 16 dp meter of what fills it, and a legend of the coloured
 * parts. Betta counts apps and, when it may read shared storage, pictures, videos and
 * downloads; the rest of the used space is not split out (stock does the same with what
 * it cannot name).
 */
final class StorageSection implements SettingsSection {
    private static final int SHOWN = 10;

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
        android.widget.TextView list = Ui.text(context, "Counting app sizes...");
        box.addView(list);
        Context app = context.getApplicationContext();
        new Thread(() -> {
            Map<StorageMeter.Kind, Long> counted = new EnumMap<>(StorageMeter.Kind.class);
            String text = biggestApps(app, counted);
            countMedia(app, counted);
            List<StorageMeter.Part> parts = StorageMeter.parts(counted, partition, free, manyUsers);
            list.post(() -> {
                list.setText(text);
                showParts(context, meter, legend, parts);
            });
        }, "storage").start();
        return box;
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

    private static String biggestApps(Context context, Map<StorageMeter.Kind, Long> counted) {
        boolean usage = Usage.hasAccess(context);
        PackageManager pm = context.getPackageManager();
        Map<String, Long> sizes = new HashMap<>();
        Map<String, String> labels = new HashMap<>();
        for (ApplicationInfo info : pm.getInstalledApplications(0)) {
            long bytes = usage ? AppDetails.totalBytes(context, info.packageName) : -1;
            if (bytes < 0) bytes = new File(info.sourceDir).length();
            sizes.put(info.packageName, bytes);
            // Stock's "apps" part counts what the user installed, not the system's own apps.
            if ((info.flags & ApplicationInfo.FLAG_SYSTEM) == 0) {
                counted.merge(StorageMeter.Kind.APPS, bytes, Long::sum);
            }
            labels.put(info.packageName, String.valueOf(info.loadLabel(pm)));
        }
        StringBuilder list = new StringBuilder(usage
                ? "Biggest apps (app, data and cache):\n"
                : "Biggest apps by APK size (app data needs usage access):\n");
        for (String pkg : SettingsText.biggest(sizes, SHOWN)) {
            list.append("\n").append(labels.get(pkg)).append("  ")
                    .append(Formatter.formatShortFileSize(context, sizes.get(pkg)));
        }
        return list.toString();
    }
}
