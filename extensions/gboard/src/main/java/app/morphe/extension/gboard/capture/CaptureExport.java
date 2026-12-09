package app.morphe.extension.gboard.capture;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.HashSet;
import java.util.Set;

/**
 * Mirrors the private capture logs into Downloads/gboard-capture/ so the owner can open and share
 * them with a file app. Runs at most once an hour, on a background thread, and never throws.
 *
 * Android 10+: written through MediaStore, which needs no storage permission and only lets this
 * app see and change the files it created. Older Android: the app's own external files folder.
 * Exported files whose source log was deleted (older than the retention window) are deleted too.
 */
final class CaptureExport {
    static final String SUBDIR = "gboard-capture";
    private static final long MIN_INTERVAL_MS = 60L * 60L * 1000L;
    private static final String PREFS = "capture";
    private static final String LAST_EXPORT = "lastExport";
    private static final String RELATIVE_PATH = Environment.DIRECTORY_DOWNLOADS + "/" + SUBDIR + "/";

    private CaptureExport() {}

    /** Start an export if the last one was over an hour ago. */
    static void maybeExport(final Context ctx, final File logDir, long now) {
        try {
            SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            if (now - sp.getLong(LAST_EXPORT, 0L) < MIN_INTERVAL_MS) return;
            sp.edit().putLong(LAST_EXPORT, now).apply();
            Thread t = new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        exportAll(ctx, logDir);
                    } catch (Throwable ignored) {
                        // exporting must never affect typing
                    }
                }
            }, "capture-export");
            t.setDaemon(true);
            t.start();
        } catch (Throwable ignored) {
        }
    }

    /** Export every log now, on the calling thread. Returns how many log files were exported. */
    static int exportNow(Context ctx, File logDir) throws Exception {
        exportAll(ctx, logDir);
        int n = 0;
        File[] files = logDir.listFiles();
        if (files != null) for (File f : files) if (CaptureLog.exportName(f.getName()) != null) n++;
        return n;
    }

    /** Delete every exported file this app made. */
    static void deleteAll(Context ctx) {
        try {
            exportAllKeeping(ctx, new HashSet<String>());
        } catch (Throwable ignored) {
        }
    }

    private static void exportAll(Context ctx, File logDir) throws Exception {
        Set<String> keep = new HashSet<String>();
        File[] files = logDir.listFiles();
        if (files != null) {
            for (File f : files) {
                String name = CaptureLog.exportName(f.getName());
                if (name == null) continue;
                keep.add(name);
                copy(ctx, f, name);
            }
        }
        exportAllKeeping(ctx, keep);
    }

    private static void copy(Context ctx, File src, String name) throws Exception {
        OutputStream out = null;
        InputStream in = new FileInputStream(src);
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                ContentResolver r = ctx.getContentResolver();
                Uri uri = find(r, name);
                if (uri == null) {
                    ContentValues v = new ContentValues();
                    v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
                    v.put(MediaStore.MediaColumns.MIME_TYPE, "text/plain");
                    v.put(MediaStore.MediaColumns.RELATIVE_PATH, RELATIVE_PATH);
                    uri = r.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
                }
                if (uri == null) return;
                out = r.openOutputStream(uri, "wt"); // "wt" truncates, so a re-export overwrites
            } else {
                File dir = ctx.getExternalFilesDir(SUBDIR);
                if (dir == null) return;
                //noinspection ResultOfMethodCallIgnored
                dir.mkdirs();
                out = new FileOutputStream(new File(dir, name), false);
            }
            if (out == null) return;
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            out.flush();
        } finally {
            try { in.close(); } catch (Exception ignored) { }
            if (out != null) try { out.close(); } catch (Exception ignored) { }
        }
    }

    /** Delete exported files whose names are not in {@code keep}. */
    private static void exportAllKeeping(Context ctx, Set<String> keep) {
        if (Build.VERSION.SDK_INT >= 29) {
            ContentResolver r = ctx.getContentResolver();
            Cursor c = r.query(MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    new String[]{MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME},
                    MediaStore.MediaColumns.RELATIVE_PATH + "=?", new String[]{RELATIVE_PATH}, null);
            if (c == null) return;
            try {
                while (c.moveToNext()) {
                    String name = c.getString(1);
                    if (name != null && (name.startsWith("gboard-capture-") || name.startsWith("gboard-words-")) && !keep.contains(name)) {
                        r.delete(Uri.withAppendedPath(MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                                String.valueOf(c.getLong(0))), null, null);
                    }
                }
            } finally {
                c.close();
            }
        } else {
            File dir = ctx.getExternalFilesDir(SUBDIR);
            File[] files = dir == null ? null : dir.listFiles();
            if (files != null) for (File f : files) {
                if (!keep.contains(f.getName())) //noinspection ResultOfMethodCallIgnored
                    f.delete();
            }
        }
    }

    private static Uri find(ContentResolver r, String name) {
        Cursor c = r.query(MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                new String[]{MediaStore.MediaColumns._ID},
                MediaStore.MediaColumns.DISPLAY_NAME + "=? AND " + MediaStore.MediaColumns.RELATIVE_PATH + "=?",
                new String[]{name, RELATIVE_PATH}, null);
        if (c == null) return null;
        try {
            if (c.moveToFirst()) {
                return Uri.withAppendedPath(MediaStore.Downloads.EXTERNAL_CONTENT_URI, String.valueOf(c.getLong(0)));
            }
            return null;
        } finally {
            c.close();
        }
    }
}
