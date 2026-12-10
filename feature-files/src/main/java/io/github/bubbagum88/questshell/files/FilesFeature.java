package io.github.bubbagum88.questshell.files;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import io.github.bubbagum88.questshell.core.AppEntry;
import io.github.bubbagum88.questshell.core.Root;
import io.github.bubbagum88.questshell.core.ShellFeature;
import io.github.bubbagum88.questshell.core.ShellHost;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The Files panel (spec 22, account-free half): the headset's own screenshots
 * and recordings, newest first; tap to open, long-press to share through
 * Android's own share sheet. Betta reads the two Oculus capture folders
 * through MediaStore and does nothing with Meta's cloud — no sync, no unsync,
 * no Meta share sheet (spec 22, "our deliberate changes").
 *
 * <p>The capture folders and labels are in a pure {@link MediaFiles}
 * (unit-tested); this is the thin Android layer that queries and draws them.
 */
public final class FilesFeature implements ShellFeature {
    private static final int MAX = 50;

    private Context context;
    private LinearLayout list;
    private final Handler main = new Handler(Looper.getMainLooper());

    private static final class Item {
        final Uri uri;
        final String name;
        final String mime;
        final long size;
        final long modified;
        final MediaFiles.Kind kind;

        Item(Uri uri, String name, String mime, long size, long modified) {
            this.uri = uri;
            this.name = name;
            this.mime = mime;
            this.size = size;
            this.modified = modified;
            this.kind = MediaFiles.kind(null, mime);
        }
    }

    @Override public String title() { return "Files"; }

    @Override public boolean fillsSpace() { return true; }

    @Override
    public View createView(ShellHost host, ViewGroup parent) {
        context = parent.getContext();
        ScrollView scroll = new ScrollView(context);
        list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        return scroll;
    }

    @Override public void onAppsChanged(List<AppEntry> apps) {}

    @Override
    public void onShow() {
        if (context != null) load();
    }

    /** MediaStore is slow; read it off the main thread, then draw. */
    private void load() {
        final Context app = context.getApplicationContext();
        new Thread(() -> {
            List<Item> items = query(app);
            main.post(() -> draw(items));
        }, "files").start();
    }

    private List<Item> query(Context app) {
        List<Item> items = new ArrayList<>();
        Uri[] collections = {
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        };
        String[] projection = {
                MediaStore.MediaColumns._ID,
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.SIZE,
                MediaStore.MediaColumns.DATE_MODIFIED,
                MediaStore.MediaColumns.DATA,
                MediaStore.MediaColumns.MIME_TYPE
        };
        for (Uri collection : collections) {
            try (Cursor c = app.getContentResolver().query(collection, projection, null, null,
                    MediaStore.MediaColumns.DATE_MODIFIED + " DESC")) {
                if (c == null) continue;
                int idCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns._ID);
                int nameCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME);
                int sizeCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE);
                int modCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED);
                int dataCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DATA);
                int mimeCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE);
                while (c.moveToNext()) {
                    if (!MediaFiles.isCapture(c.getString(dataCol))) continue;
                    Uri uri = ContentUris.withAppendedId(collection, c.getLong(idCol));
                    items.add(new Item(uri, c.getString(nameCol), c.getString(mimeCol),
                            c.getLong(sizeCol), c.getLong(modCol)));
                }
            } catch (RuntimeException e) {
                // No permission or provider trouble: show whatever was gathered.
            }
        }
        Collections.sort(items, (a, b) -> Long.compare(b.modified, a.modified));
        return items.size() > MAX ? new ArrayList<>(items.subList(0, MAX)) : items;
    }

    private void draw(List<Item> items) {
        if (list == null) return;
        list.removeAllViews();
        if (items.isEmpty()) {
            if (context.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE)
                    != PackageManager.PERMISSION_GRANTED) {
                // A runtime permission: even as a system app nobody has granted it.
                list.addView(text("Betta can't see your captures: it needs storage access.", false));
                TextView grant = text("Allow with root", true);
                grant.setOnClickListener(v -> grantStorage());
                list.addView(grant);
                return;
            }
            list.addView(text("No screenshots or recordings yet.", false));
            return;
        }
        for (Item item : items) {
            String label = (item.kind == MediaFiles.Kind.VIDEO ? "Video" : "Photo")
                    + "   " + item.name + "   " + MediaFiles.formatSize(item.size);
            TextView row = text(label, true);
            row.setOnClickListener(v -> open(item));
            row.setOnLongClickListener(v -> {
                share(item);
                return true;
            });
            list.addView(row);
        }
    }

    /** {@code pm grant} as root: a fixed command with Betta's own package name. */
    private void grantStorage() {
        String pkg = context.getPackageName();
        new Thread(() -> {
            Root.Result r = Root.run("pm grant " + pkg + " " + Manifest.permission.READ_EXTERNAL_STORAGE, 30);
            main.post(() -> {
                if (!r.ok()) {
                    Toast.makeText(context, "Couldn't allow it: " + r.output, Toast.LENGTH_LONG).show();
                }
                load();
            });
        }, "files-grant").start();
    }

    private void open(Item item) {
        try {
            context.startActivity(new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(item.uri, item.mime)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(context, "Nothing here can open this file", Toast.LENGTH_LONG).show();
        }
    }

    private void share(Item item) {
        Intent send = new Intent(Intent.ACTION_SEND)
                .setType(item.mime == null ? "*/*" : item.mime)
                .putExtra(Intent.EXTRA_STREAM, item.uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            context.startActivity(Intent.createChooser(send, "Share")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(context, "Nothing here can share this file", Toast.LENGTH_LONG).show();
        }
    }

    private TextView text(String s, boolean clickable) {
        TextView v = new TextView(context);
        v.setText(s);
        v.setTextColor(context.getColor(io.github.bubbagum88.questshell.core.R.color.vr_text_primary));
        v.setTextSize(15);
        float density = context.getResources().getDisplayMetrics().density;
        int pad = Math.round(10 * density);
        v.setPadding(pad, pad, pad, pad);
        v.setClickable(clickable);
        return v;
    }
}
