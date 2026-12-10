/*
 * Flyboy Patches
 * https://github.com/flyboy-byte/flyboy-patches
 *
 * Stands in for the Hushfacebook logger the ported navigation classes call
 * (https://github.com/SysAdminDoc/Hushfacebook, GPL-3.0). Same call shapes, plain android.util.Log.
 */
package app.morphe.extension.facebook.shim;

import android.util.Log;

public final class Logger {
    private static final String TAG = "morphe: ";

    /** A message built only when it is written. */
    public interface LogMessage {
        String buildMessageString();
    }

    private Logger() {
    }

    public static void printDebug(LogMessage message) {
        try {
            Log.d(TAG + "debug", message.buildMessageString());
        } catch (Throwable ignored) {
            // Logging never breaks Facebook.
        }
    }

    public static void diagnosticDebug(DiagnosticCategory category, String source, LogMessage message) {
        try {
            Log.d(TAG + source, message.buildMessageString());
        } catch (Throwable ignored) {
            // Logging never breaks Facebook.
        }
    }

    public static void diagnosticInfo(DiagnosticCategory category, String source, LogMessage message) {
        try {
            Log.i(TAG + source, message.buildMessageString());
        } catch (Throwable ignored) {
            // Logging never breaks Facebook.
        }
    }
}
