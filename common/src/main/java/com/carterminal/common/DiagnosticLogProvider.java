package com.carterminal.common;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;

/** Read-only, grant-only provider for sharing an explicitly requested diagnostic snapshot. */
public final class DiagnosticLogProvider extends ContentProvider {
    public static Uri getUri(Context context) {
        return Uri.parse("content://" + context.getPackageName() + ".diagnostic-logs/diagnostics.txt");
    }

    @Override public boolean onCreate() { return true; }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!"r".equals(mode) || uri == null || !"diagnostics.txt".equals(uri.getLastPathSegment()))
            throw new FileNotFoundException("Diagnostic export is read-only");
        try {
            File snapshot = CarLog.export(getContext());
            return ParcelFileDescriptor.open(snapshot, ParcelFileDescriptor.MODE_READ_ONLY);
        } catch (IOException error) {
            FileNotFoundException failure = new FileNotFoundException("Could not export diagnostics");
            failure.initCause(error);
            throw failure;
        }
    }

    @Override public String getType(Uri uri) { return "text/plain"; }

    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] args, String order) {
        File file;
        try { file = CarLog.export(getContext()); } catch (IOException error) { file = null; }
        MatrixCursor cursor = new MatrixCursor(new String[]{"_display_name", "_size"});
        cursor.addRow(new Object[]{"carterminal-diagnostics.txt", file != null && file.isFile() ? file.length() : 0L});
        return cursor;
    }

    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException("Read only"); }
    @Override public int delete(Uri uri, String selection, String[] args) { throw new UnsupportedOperationException("Read only"); }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] args) { throw new UnsupportedOperationException("Read only"); }
}
