package io.github.bubbagum88.questshell.service.library;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Process;
import android.util.Log;

import java.util.Collections;
import java.util.List;

import io.github.bubbagum88.questshell.core.services.Library;

/**
 * Read-only provider for the library, at {@code content://<app id>.library}
 * (docs/SERVICE-LIBRARY.md). Paths are stock's: {@code apps} and
 * {@code apps/<package>} give full rows (root, system or Betta only, as stock
 * limits its library provider to trusted callers); {@code public/apps} and
 * {@code public/apps/<package>} give stock's three public columns to anyone,
 * like stock's public library provider. Our own authority, so it never clashes
 * with Meta's OCMS on a stock headset.
 */
public final class LibraryProvider extends ContentProvider {

    static Uri uri(Context context) {
        return Uri.parse("content://" + context.getPackageName() + ".library");
    }

    @Override public boolean onCreate() { return true; }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sort) {
        LibraryRules.Route route = LibraryRules.route(uri.getPathSegments());
        if (route == null) throw new IllegalArgumentException("Invalid uri: " + uri);
        boolean pub = route == LibraryRules.Route.PUBLIC_APPS || route == LibraryRules.Route.PUBLIC_APP;
        if (!pub && !LibraryRules.mayReadFull(Binder.getCallingUid(), Process.myUid())) {
            throw new SecurityException("Full library rows are for root, system or Betta; use public/apps");
        }
        LibraryService service = LibraryService.get();
        List<Library.App> rows;
        if (service == null) {
            Log.w(LibraryService.TAG, "query before the library started: " + uri);
            rows = Collections.emptyList();
        } else if (route == LibraryRules.Route.APP || route == LibraryRules.Route.PUBLIC_APP) {
            Library.App one = service.app(uri.getLastPathSegment());
            if (one == null) return null;   // stock answers null for an app it does not know
            rows = Collections.singletonList(one);
        } else {
            rows = service.apps();
        }
        MatrixCursor cursor = new MatrixCursor(pub ? LibraryRules.PUBLIC_COLUMNS : LibraryRules.APP_COLUMNS,
                rows.size());
        for (Library.App a : rows) cursor.addRow(pub ? LibraryRules.publicRow(a) : LibraryRules.appRow(a));
        if (getContext() != null) cursor.setNotificationUri(getContext().getContentResolver(), uri);
        return cursor;
    }

    @Override public String getType(Uri uri) { return null; }

    @Override public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException("insert not supported");
    }

    @Override public int delete(Uri uri, String selection, String[] args) {
        throw new UnsupportedOperationException("delete not supported");
    }

    @Override public int update(Uri uri, ContentValues values, String selection, String[] args) {
        throw new UnsupportedOperationException("update not supported");
    }
}
