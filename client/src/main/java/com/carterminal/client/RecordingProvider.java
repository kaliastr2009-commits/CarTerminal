package com.carterminal.client;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import java.io.File;
import java.io.FileNotFoundException;
import java.util.regex.Pattern;

/** Read-only, grant-only provider for MP4 recordings created by CarTerminal. */
public final class RecordingProvider extends ContentProvider {
    private static final Pattern NAME = Pattern.compile("carterminal-[0-9]{8}-[0-9]{6}-[0-9]{3}\\.mp4");

    public static Uri getUri(Context context, File file) {
        if (context == null || file == null || !NAME.matcher(file.getName()).matches())
            throw new IllegalArgumentException("Invalid CarTerminal recording");
        return Uri.parse("content://" + context.getPackageName() + ".recordings/" + file.getName());
    }

    private File directory() {
        Context context = getContext();
        if (context == null) return null;
        File dir = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES);
        return dir == null ? new File(context.getFilesDir(), "recordings") : dir;
    }

    private File resolve(Uri uri) throws FileNotFoundException {
        if (uri == null || uri.getLastPathSegment() == null || !NAME.matcher(uri.getLastPathSegment()).matches())
            throw new FileNotFoundException("Invalid recording URI");
        File dir = directory();
        File file = new File(dir, uri.getLastPathSegment());
        try {
            if (!file.getCanonicalFile().getParentFile().equals(dir.getCanonicalFile()) || !file.isFile())
                throw new FileNotFoundException("Recording not found");
        } catch (java.io.IOException error) {
            throw new FileNotFoundException("Recording path is unavailable");
        }
        return file;
    }

    @Override public boolean onCreate() { return true; }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!"r".equals(mode)) throw new FileNotFoundException("Recording is read-only");
        return ParcelFileDescriptor.open(resolve(uri), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override public String getType(Uri uri) { return "video/mp4"; }

    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] args, String order) {
        MatrixCursor cursor = new MatrixCursor(new String[]{"_display_name", "_size"});
        try {
            File file = resolve(uri);
            cursor.addRow(new Object[]{file.getName(), file.length()});
        } catch (FileNotFoundException error) {
            cursor.addRow(new Object[]{"carterminal-recording.mp4", 0L});
        }
        return cursor;
    }

    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException("Read only"); }
    @Override public int delete(Uri uri, String selection, String[] args) { throw new UnsupportedOperationException("Read only"); }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] args) { throw new UnsupportedOperationException("Read only"); }
}
