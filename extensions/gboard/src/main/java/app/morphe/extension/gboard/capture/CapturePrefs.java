package app.morphe.extension.gboard.capture;

import android.content.Context;
import android.content.SharedPreferences;

/** The two switches on the settings screen. Stored in the patched app's own preferences. */
final class CapturePrefs {
    static final String PREFS = "capture";
    private static final String PAUSED = "paused";
    private static final String AUTO_EXPORT = "autoExport";

    private CapturePrefs() {}

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static boolean paused(Context c) { return sp(c).getBoolean(PAUSED, false); }
    static void setPaused(Context c, boolean v) { sp(c).edit().putBoolean(PAUSED, v).apply(); }

    /** Off by default: export is a button on the settings screen. */
    static boolean autoExport(Context c) { return sp(c).getBoolean(AUTO_EXPORT, false); }
    static void setAutoExport(Context c, boolean v) { sp(c).edit().putBoolean(AUTO_EXPORT, v).apply(); }
}
