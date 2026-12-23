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
import java.util.ArrayList;
import java.util.List;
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
    /** Hide sponsored listings in Marketplace's feed, and its video ads. */
    public static final String HIDE_SPONSORED = "hide_sponsored";
    /** Take ads out of Marketplace search results. */
    public static final String HIDE_SEARCH_ADS = "hide_search_ads";
    /** Hide listings whose title holds a word of the list. */
    public static final String HIDE_TITLES = "hide_titles";
    /** The list itself, comma separated. */
    public static final String TITLE_WORDS = "title_words";
    /** Words the list starts with. Whole words, matched without regard to case. */
    public static final String DEFAULT_TITLE_WORDS = "sexy, nude, naked, lingerie, thong, porn, hentai, ecchi, "
            + "oppai, nsfw, escort, fetish, bdsm, dildo, vibrator, sex toy, sex doll, adult toy, onlyfans, "
            + "erotic, stripper, topless, busty";
    /** Stop Facebook's own update prompts, which a patched app can't follow. */
    public static final String STOP_UPDATES = "stop_updates";
    /** Hide listings with made-up stand-in prices ($1, $123, $1234, $1111, $999999). */
    public static final String HIDE_FAKE_PRICES = "hide_fake_prices";
    /** Hide free ($0) listings unless the search explicitly asks for free. */
    public static final String HIDE_FREE_LISTINGS = "hide_free_listings";
    /** Comma or newline separated seller IDs (digits) to hide from Marketplace. */
    public static final String BLOCKED_SELLERS = "blocked_sellers";
    /** Don't tell others you're typing. */
    public static final String HIDE_TYPING = "hide_typing";
    /** Don't tell people you read their chat messages. */
    public static final String HIDE_READ_RECEIPTS = "hide_read_receipts";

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

    /** The saved text of [key], or [fallback]. */
    public static String getString(String key, String fallback) {
        try {
            String value = load().getProperty(key);
            return value == null ? fallback : value;
        } catch (Throwable failure) {
            return fallback;
        }
    }

    /** The comma or line separated list saved under [key], or [fallback]'s, as trimmed words. */
    public static List<String> words(String key, String fallback) {
        List<String> out = new ArrayList<>();
        for (String word : getString(key, fallback).split("[,\\n]")) {
            String trimmed = word.trim();
            if (!trimmed.isEmpty()) out.add(trimmed);
        }
        return out;
    }

    public static void set(String key, boolean value) {
        setString(key, Boolean.toString(value));
    }

    /** Saves [key]. Writes a copy and renames it over the file, so a crash can't leave half a file. */
    public static synchronized void setString(String key, String value) {
        File target = file;
        if (target == null) return;
        try {
            Properties next = new Properties();
            next.putAll(load());
            next.setProperty(key, value);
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
