package io.github.bubbagum88.questshell.sharing;

import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.net.Uri;
import android.provider.MediaStore;
import android.util.Size;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The newest headset captures for the Sharing panel's "Recent" grid: photos
 * and videos under {@code /Oculus/Screenshots/} and {@code /Oculus/VideoShots/}
 * (where the headset's capture service saves them; the Files panel reads the
 * same folders), newest first, from MediaStore.
 */
final class RecentCaptures {
    private RecentCaptures() { }

    static final class Item {
        final Uri uri;
        final String name, mime;
        final long modified;
        final boolean video;

        Item(Uri uri, String name, String mime, long modified, boolean video) {
            this.uri = uri;
            this.name = name;
            this.mime = mime;
            this.modified = modified;
            this.video = video;
        }
    }

    static boolean isCapture(String path) {
        return path != null && (path.contains("/Oculus/Screenshots/") || path.contains("/Oculus/VideoShots/"));
    }

    /** Up to {@code max} captures, newest first; empty without storage access. */
    static List<Item> newest(Context app, int max) {
        List<Item> items = new ArrayList<>();
        Uri[] collections = {MediaStore.Images.Media.EXTERNAL_CONTENT_URI, MediaStore.Video.Media.EXTERNAL_CONTENT_URI};
        String[] projection = {MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.DATE_MODIFIED, MediaStore.MediaColumns.DATA, MediaStore.MediaColumns.MIME_TYPE};
        for (int k = 0; k < collections.length; k++) {
            try (Cursor c = app.getContentResolver().query(collections[k], projection, null, null,
                    MediaStore.MediaColumns.DATE_MODIFIED + " DESC")) {
                if (c == null) continue;
                while (c.moveToNext() && items.size() < max * 2) {
                    if (!isCapture(c.getString(3))) continue;
                    items.add(new Item(ContentUris.withAppendedId(collections[k], c.getLong(0)),
                            c.getString(1), c.getString(4), c.getLong(2), k == 1));
                }
            } catch (RuntimeException e) {
                // No storage permission or provider trouble: show what was gathered.
            }
        }
        Collections.sort(items, (a, b) -> Long.compare(b.modified, a.modified));
        return items.size() > max ? new ArrayList<>(items.subList(0, max)) : items;
    }

    /** A thumbnail at about this size, or null. */
    static Bitmap thumbnail(Context app, Item item, int w, int h) {
        try {
            return app.getContentResolver().loadThumbnail(item.uri, new Size(w, h), null);
        } catch (Exception e) {
            return null;
        }
    }
}
