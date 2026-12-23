/*
 * Flyboy Patches - standalone productivity helpers for X (NewX).
 * Adapted from crimera/piko (GPL-3.0, commit 969c49f) without settings UI or piko-library.
 */
package app.morphe.extension.newx;

import java.net.URL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Hardcoded, patch-time productivity filters for X (NewX) — same philosophy as YouTube Remove Shorts.
 * Every method fails open: unexpected input or any error leaves X's original value untouched.
 */
@SuppressWarnings("unused")
public final class ProductivityFilter {
    private static final String FOR_YOU = "ForYou";
    private static final String DISCOVER_MORE_ENTRY_ID = "tweetdetailrelatedtweets";
    private static final String VIDEOS_FOR_YOU_PREFIX = "video-carousel-";
    private static final Set<String> HIDDEN_NAV_TABS = Collections.unmodifiableSet(
            new HashSet<>(Arrays.asList("GROK", "SPACES", "COMMUNITIES")));

    private ProductivityFilter() {
    }

    /**
     * Removes the algorithmic "For You" tab from the home tab route array so X stays on Following.
     */
    public static Object hideForYouTab(Object elements) {
        if (!(elements instanceof Object[])) return elements;
        try {
            Object[] items = (Object[]) elements;
            if (items.length <= 1) return elements;
            List<Object> kept = new ArrayList<>(items.length);
            boolean changed = false;
            for (Object item : items) {
                if (isForYouTab(item)) {
                    changed = true;
                    continue;
                }
                kept.add(item);
            }
            if (!changed || kept.isEmpty()) return elements;
            return kept.toArray(new Object[0]);
        } catch (Throwable ignored) {
            return elements;
        }
    }

    private static boolean isForYouTab(Object element) {
        if (element == null) return false;
        String text = element.toString();
        return text.equals(FOR_YOU) || text.contains("homeTabType=" + FOR_YOU);
    }

    /**
     * Strips X's share tracking parameters (s= and a=) from x.com / twitter.com URLs.
     */
    public static String stripTrackingParams(String urlString) {
        if (urlString == null) return null;
        try {
            URL url = new URL(urlString);
            String host = url.getHost();
            if (host == null || (!host.equalsIgnoreCase("x.com") && !host.equalsIgnoreCase("twitter.com"))) {
                return urlString;
            }
            int hash = urlString.indexOf('#');
            String fragment = hash < 0 ? "" : urlString.substring(hash);
            String base = hash < 0 ? urlString : urlString.substring(0, hash);
            int queryIdx = base.indexOf('?');
            if (queryIdx < 0) return urlString;

            String query = base.substring(queryIdx + 1);
            StringBuilder kept = new StringBuilder();
            boolean removed = false;
            boolean first = true;
            for (String param : query.split("&", -1)) {
                int eq = param.indexOf('=');
                String name = eq < 0 ? param : param.substring(0, eq);
                if ("s".equals(name) || "a".equals(name)) {
                    removed = true;
                    continue;
                }
                if (!first) kept.append('&');
                kept.append(param);
                first = false;
            }
            if (!removed) return urlString;

            StringBuilder out = new StringBuilder(base.substring(0, queryIdx));
            if (!first) out.append('?').append(kept);
            return out.append(fragment).toString();
        } catch (Throwable ignored) {
            return urlString;
        }
    }

    /**
     * Stub filled at patch time with NewX's immutable list converter so Kotlin collections stay typed.
     */
    public static Object toImmutableList(List<?> list) {
        return list;
    }

    /**
     * Filters promoted ads, "Who to follow", "Discover more", and "Videos for you" from NewX timelines.
     * Relies on Kotlin data-class toString() labels kept across R8 builds (same anchors piko uses).
     */
    public static Object filterTimelineItems(Object timelineItems) {
        if (!(timelineItems instanceof List<?>)) return timelineItems;
        try {
            List<?> items = (List<?>) timelineItems;
            if (items.isEmpty()) return timelineItems;
            List<Object> kept = new ArrayList<>(items.size());
            boolean changed = false;
            for (Object item : items) {
                if (shouldDropTimelineItem(item)) {
                    changed = true;
                    continue;
                }
                kept.add(item);
            }
            if (!changed) return timelineItems;
            return toImmutableList(kept);
        } catch (Throwable ignored) {
            return timelineItems;
        }
    }

    private static boolean shouldDropTimelineItem(Object item) {
        if (item == null) return false;
        String text = item.toString();
        if (text.startsWith("UrtTimelineRtbImageAd(")) return true;
        if (hasNonNullField(text, "promotedMetadata=")) return true;
        if (text.contains("hasAiGeneratedDisclosure=true")) return true;
        if (text.startsWith("UrtTimelineModule(")) {
            if (text.contains("entryId=" + DISCOVER_MORE_ENTRY_ID)) return true;
            if (text.contains("entryId=" + VIDEOS_FOR_YOU_PREFIX)) return true;
            if (text.contains("entryId=who-to-follow") || text.contains("entryId=who-to-subscribe")) return true;
            if (text.contains("component=suggest_who_to_follow")) return true;
        }
        return false;
    }

    /**
     * Removes distraction navigation tabs (Grok, Spaces, Communities) from NewX's tab map
     * while preserving insertion order and keeping at least one tab.
     */
    public static Map<Object, Object> filterNavTabs(Map<Object, Object> tabData) {
        if (tabData == null || tabData.size() <= 1) return tabData;
        try {
            Map<Object, Object> filtered = new LinkedHashMap<>(tabData.size());
            boolean changed = false;
            for (Map.Entry<Object, Object> entry : tabData.entrySet()) {
                Object key = entry.getKey();
                if (key != null && HIDDEN_NAV_TABS.contains(key.toString())) {
                    changed = true;
                    continue;
                }
                filtered.put(key, entry.getValue());
            }
            if (!changed || filtered.isEmpty()) return tabData;
            return filtered;
        } catch (Throwable ignored) {
            return tabData;
        }
    }

    private static boolean hasNonNullField(String text, String label) {
        int idx = text.indexOf(label);
        while (idx >= 0) {
            int start = idx + label.length();
            if (!text.startsWith("null,", start) && !text.startsWith("null)", start)) {
                return true;
            }
            idx = text.indexOf(label, start);
        }
        return false;
    }
}
