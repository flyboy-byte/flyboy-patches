/*
 * Flyboy Patches
 * https://github.com/flyboy-byte/flyboy-patches
 */
package app.morphe.extension.facebook.shim;

/** Stand-in for Hushfacebook's filter counters: the numbers are not kept, so nothing is stored. */
public final class FeedFilterCounters {
    private FeedFilterCounters() {
    }

    public static void sawList(String route, int count) {
    }

    public static void sawKind(String route, String kind) {
    }

    public static void removed(String route, int count, String why) {
    }
}
