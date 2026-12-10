/*
 * Flyboy Patches
 * https://github.com/flyboy-byte/flyboy-patches
 */
package app.morphe.extension.facebook.shim;

import android.util.Log;

/** Stand-in for Hushfacebook's hook diagnostics: log lines only, nothing is stored. */
public final class HookStatus {
    private static final String TAG = "morphe: HookStatus";

    private HookStatus() {
    }

    public static void invoked(String family) {
        // Deliberately silent: it runs on every start.
    }

    public static void bound(String family, String hook) {
        Log.d(TAG, family + ": " + hook + " bound");
    }

    public static void counted(String family, String reason) {
        Log.d(TAG, family + ": " + reason);
    }

    public static void threw(String family, String hook, Throwable failure) {
        Log.w(TAG, family + ": " + hook + " threw", failure);
    }

    public static void missingMember(String family, String hook, String owner, String member) {
        Log.w(TAG, family + ": " + hook + " found no " + member + " on " + owner);
    }
}
