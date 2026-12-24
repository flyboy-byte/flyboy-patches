/*
 * Flyboy Patches
 * https://github.com/flyboy-byte/flyboy-patches
 *
 * Modeled on Facebook's FlyboySettings (GPL-3.0). Stores X (NewX) live toggles in one small
 * properties file so changes take effect without re-patching. Every read fails open.
 */
package app.morphe.extension.newx.settings;

import android.content.Context;
import android.util.Log;

import app.morphe.extension.newx.ProductivityFilter;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Properties;

@SuppressWarnings("unused")
public final class FlyboyXSettings {
    // Grok & navigation
    public static final String HIDE_GROK_TAB = "hide_grok_tab";
    public static final String HIDE_GROK_DRAWER = "hide_grok_drawer";
    public static final String HIDE_SPACES_TAB = "hide_spaces_tab";
    public static final String HIDE_COMMUNITIES_TAB = "hide_communities_tab";

    // Timeline & feed
    public static final String HIDE_FOR_YOU_TAB = "hide_for_you_tab";
    public static final String HIDE_ADS = "hide_ads";
    public static final String HIDE_WHO_TO_FOLLOW = "hide_who_to_follow";
    public static final String HIDE_DISCOVER_MORE = "hide_discover_more";
    public static final String HIDE_VIDEOS_FOR_YOU = "hide_videos_for_you";
    public static final String HIDE_AI_DISCLOSED = "hide_ai_disclosed";
    public static final String HIDE_NEW_POSTS_PILL = "hide_new_posts_pill";
    public static final String HIDE_SPACES_BAR = "hide_spaces_bar";
    public static final String HIDE_KEYWORDS = "hide_keywords";
    public static final String BLOCKED_KEYWORDS = "blocked_keywords";

    // Links & clutter
    public static final String CANONICAL_URLS = "canonical_urls";
    public static final String STRIP_SHARE_TRACKING = "strip_share_tracking";
    public static final String HIDE_PREMIUM_UPSELL = "hide_premium_upsell";
    public static final String DISABLE_VIDEO_SCROLL = "disable_video_scroll";

    private static final String TAG = "morphe: FlyboyXSettings";
    private static final String FILE_NAME = "flyboy_x_settings.properties";

    private static volatile File file;
    private static volatile long loadedModified = Long.MIN_VALUE;
    private static volatile Properties cache = new Properties();

    private FlyboyXSettings() {
    }

    /** Connects the settings file to {@link ProductivityFilter} once per process. */
    public static void init(Context context) {
        try {
            if (file == null && context != null) {
                file = new File(context.getFilesDir(), FILE_NAME);
            }
            ProductivityFilter.setConfigSource(FlyboyXSettings::get, FlyboyXSettings::getString);
        } catch (Throwable failure) {
            Log.w(TAG, "init failed", failure);
        }
    }

    public static boolean get(String key, boolean fallback) {
        try {
            String value = load().getProperty(key);
            return value == null ? fallback : Boolean.parseBoolean(value);
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    public static String getString(String key, String fallback) {
        try {
            String value = load().getProperty(key);
            return value == null ? fallback : value;
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    public static void set(String key, boolean value) {
        setString(key, Boolean.toString(value));
    }

    public static synchronized void setString(String key, String value) {
        File target = file;
        if (target == null) return;
        try {
            Properties next = new Properties();
            next.putAll(load());
            next.setProperty(key, value == null ? "" : value);
            File temp = new File(target.getParentFile(), FILE_NAME + ".tmp");
            try (FileOutputStream out = new FileOutputStream(temp)) {
                next.store(out, "Flyboy X Settings");
            }
            if (!temp.renameTo(target)) {
                try (FileOutputStream out = new FileOutputStream(target)) {
                    next.store(out, "Flyboy X Settings");
                }
                //noinspection ResultOfMethodCallIgnored
                temp.delete();
            }
            cache = next;
            loadedModified = target.lastModified();
        } catch (Throwable failure) {
            Log.w(TAG, "could not save " + key, failure);
        }
    }

    private static synchronized Properties load() {
        File target = file;
        if (target == null || !target.exists()) return cache;
        long modified = target.lastModified();
        if (modified == loadedModified) return cache;
        Properties next = new Properties();
        try (FileInputStream in = new FileInputStream(target)) {
            next.load(in);
            cache = next;
            loadedModified = modified;
        } catch (IOException failure) {
            Log.w(TAG, "could not read settings", failure);
        }
        return cache;
    }

    // Convenience wrappers called directly from bytecode hooks (0-arg, fail-open).
    public static boolean shouldHideGrokDrawer() {
        return get(HIDE_GROK_DRAWER, false);
    }

    public static boolean shouldHideNewPostsPill() {
        return get(HIDE_NEW_POSTS_PILL, true);
    }

    public static boolean shouldHideSpacesBar() {
        return get(HIDE_SPACES_BAR, true);
    }

    public static boolean shouldHidePremiumUpsell() {
        return get(HIDE_PREMIUM_UPSELL, true);
    }

    public static boolean shouldDisableVideoScroll() {
        return get(DISABLE_VIDEO_SCROLL, true);
    }

    public static boolean useCanonicalUrls() {
        return get(CANONICAL_URLS, true);
    }

    public static String pickCanonicalUrl(String baseUrl, String expandedUrl) {
        return expandedUrl != null && useCanonicalUrls() ? expandedUrl : baseUrl;
    }
}
