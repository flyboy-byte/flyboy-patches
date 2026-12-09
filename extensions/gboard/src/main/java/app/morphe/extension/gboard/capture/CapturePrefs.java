package app.morphe.extension.gboard.capture;

import android.content.Context;
import android.content.SharedPreferences;

/** The switches on the settings screen. Stored in the patched app's own preferences. */
final class CapturePrefs {
    static final String PREFS = "capture";
    private static final String PAUSED = "paused";
    private static final String AUTO_EXPORT = "autoExport";
    private static final String RECORD_TAPS = "recordTaps";
    private static final String WORD_SAMPLES = "wordSamples";

    private CapturePrefs() {}

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static boolean paused(Context c) { return sp(c).getBoolean(PAUSED, false); }
    static void setPaused(Context c, boolean v) { sp(c).edit().putBoolean(PAUSED, v).apply(); }

    /** Off by default: export is a button on the settings screen. */
    static boolean autoExport(Context c) { return sp(c).getBoolean(AUTO_EXPORT, false); }
    static void setAutoExport(Context c, boolean v) { sp(c).edit().putBoolean(AUTO_EXPORT, v).apply(); }

    /**
     * Off by default. Recording taps wraps the keyboard window's event handler, which may
     * interfere with Gboard features such as the clipboard panel.
     */
    static boolean recordTaps(Context c) { return sp(c).getBoolean(RECORD_TAPS, false); }
    static void setRecordTaps(Context c, boolean v) { sp(c).edit().putBoolean(RECORD_TAPS, v).apply(); }

    /** Off by default: stores real words for autocorrect fixes only, kept 7 days. */
    static boolean wordSamples(Context c) { return sp(c).getBoolean(WORD_SAMPLES, false); }
    static void setWordSamples(Context c, boolean v) { sp(c).edit().putBoolean(WORD_SAMPLES, v).apply(); }
}
