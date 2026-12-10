/*
 * Flyboy Patches
 * https://github.com/flyboy-byte/flyboy-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */
package app.morphe.extension.facebook.settings;

import android.content.Context;
import android.util.Log;

import androidx.annotation.Nullable;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Properties;

/**
 * The few switches of the Marketplace only patch, kept in one small file in Facebook's private
 * storage. A file rather than SharedPreferences because Facebook runs its push service in a second
 * process: SharedPreferences cache per process, so a switch flipped in the main process would not
 * reach the notification filter until Facebook restarted. Here every read checks the file's
 * modification time, so the other process sees a change on its next push.
 *
 * <p>Every read fails open to its default and never throws.
 */
public final class FlyboySettings {
    /** Block the pushes Facebook sends that are not about Marketplace, chats or your own activity. */
    public static final String QUIET_NOTIFICATIONS = "quiet_notifications";
    /** Hide sponsored listings and search ads in Marketplace. */
    public static final String HIDE_SPONSORED = "hide_sponsored";

    private static final String TAG = "morphe: FlyboySettings";
    private static final String FILE_NAME = "flyboy_settings.properties";

    @Nullable
    private static volatile File file;
    private static volatile long loadedModified = Long.MIN_VALUE;
    private static volatile Properties cache = new Properties();

    private FlyboySettings() {
    }

    /** Remembers where the file lives. Called once per process from the application's onCreate. */
    public static void init(Context context) {
        try {
            if (file == null) file = new File(context.getFilesDir(), FILE_NAME);
        } catch (Throwable failure) {
            Log.w(TAG, "init failed", failure);
        }
    }

    /** The saved value of [key], or [fallback] when nothing is saved or the file can't be read. */
    public static boolean get(String key, boolean fallback) {
        try {
            String value = load().getProperty(key);
            return value == null ? fallback : Boolean.parseBoolean(value);
        } catch (Throwable failure) {
            return fallback;
        }
    }

    /** Saves [key]. Writes a copy and renames it over the file, so a crash can't leave half a file. */
    public static synchronized void set(String key, boolean value) {
        File target = file;
        if (target == null) return;
        try {
            Properties next = new Properties();
            next.putAll(load());
            next.setProperty(key, Boolean.toString(value));
            File temp = new File(target.getParentFile(), FILE_NAME + ".tmp");
            try (FileOutputStream out = new FileOutputStream(temp)) {
                next.store(out, null);
            }
            if (!temp.renameTo(target)) throw new IOException("could not replace " + target);
            loadedModified = Long.MIN_VALUE;
        } catch (Throwable failure) {
            Log.w(TAG, "could not save " + key, failure);
        }
    }

    private static synchronized Properties load() throws IOException {
        File source = file;
        if (source == null || !source.isFile()) {
            cache = new Properties();
            loadedModified = Long.MIN_VALUE;
            return cache;
        }
        long modified = source.lastModified();
        if (modified != loadedModified) {
            Properties fresh = new Properties();
            try (FileInputStream in = new FileInputStream(source)) {
                fresh.load(in);
            }
            cache = fresh;
            loadedModified = modified;
        }
        return cache;
    }
}
