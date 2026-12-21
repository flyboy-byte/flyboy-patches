/*
 * Flyboy Patches
 * https://github.com/flyboy-byte/flyboy-patches
 */
package app.morphe.extension.facebook.shim;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Stand-in for Hushfacebook's filter counters. Only how often each thing was taken out is kept, in
 * memory, for the settings dialog; it starts from zero each time Facebook does.
 */
public final class FeedFilterCounters {
    private static final Map<String, AtomicInteger> totals = new ConcurrentHashMap<>();

    private FeedFilterCounters() {
    }

    public static void sawList(String route, int count) {
    }

    public static void sawKind(String route, String kind) {
    }

    public static void removed(String route, int count, String why) {
        if (count > 0) totals.computeIfAbsent(why, key -> new AtomicInteger()).addAndGet(count);
    }

    /** How often [why] was counted since this process started. */
    public static int count(String why) {
        AtomicInteger total = totals.get(why);
        return total == null ? 0 : total.get();
    }
}
