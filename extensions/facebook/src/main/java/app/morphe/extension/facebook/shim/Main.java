/*
 * Flyboy Patches
 * https://github.com/flyboy-byte/flyboy-patches
 */
package app.morphe.extension.facebook.shim;

import android.os.Handler;
import android.os.Looper;

/** Posts work to the main thread, the one call the ported start-tab code needs from a utility class. */
public final class Main {
    private Main() {
    }

    public static void runOnMainThreadDelayed(Runnable runnable, long delayMillis) {
        new Handler(Looper.getMainLooper()).postDelayed(runnable, delayMillis);
    }
}
