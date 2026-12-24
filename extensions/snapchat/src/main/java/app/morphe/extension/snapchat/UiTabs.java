/*
 * Copyright 2026 josselinonduty
 * https://github.com/josselinonduty/morphe-patches (GPL-3.0).
 * Modified for Flyboy Patches: standalone patch-time tab filtering (no runtime settings UI).
 */
package app.morphe.extension.snapchat;

import android.util.Log;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class UiTabs {
    private UiTabs() {}

    public static final int MAP = 1;
    public static final int STORIES = 2;
    public static final int SPOTLIGHT = 4;

    private static final Pattern ENDS = Pattern.compile("sourcePageType=(\\w+), destinationPageType=(\\w+)");
    private static final Pattern PAGE_TYPE = Pattern.compile("\\bpageType=(\\w+)");

    private static int hidden;
    private static volatile String cameraLabel = "";
    private static List<?> source;
    private static int sourceMask;
    private static List<Object> cached;
    private static final List<String> order = new ArrayList<>();
    private static final Map<String, Object> pages = new HashMap<>();

    public static synchronized void hide(int mask) {
        hidden |= mask;
    }

    public static void setCameraLabel(String label) {
        cameraLabel = label;
    }

    public static String gamesFallbackLabel() {
        return cameraLabel;
    }

    public static synchronized List<Object> filter(List<?> tabs) {
        if (tabs == null || tabs.isEmpty()) return Collections.emptyList();
        int mask = hidden;
        if (cached != null && tabs == source && mask == sourceMask) {
            return cached;
        }
        List<Object> kept = new ArrayList<>();
        order.clear();
        for (Object tab : tabs) {
            order.add(pageName(tab));
            if ((mask & maskOf(tab)) == 0) {
                kept.add(tab);
            }
        }
        source = tabs;
        sourceMask = mask;
        cached = kept.isEmpty() ? Collections.unmodifiableList(tabs) : Collections.unmodifiableList(kept);
        return cached;
    }

    private static String pageName(Object tab) {
        if (tab == null) return null;
        Matcher page = PAGE_TYPE.matcher(tab.toString());
        return page.find() ? page.group(1) : null;
    }

    private static int maskOf(Object tab) {
        String name = pageName(tab);
        if (name == null) {
            Log.w("FlyboySnap", "tab without a page type, kept: " + tab);
            return 0;
        }
        return maskOfName(name);
    }

    private static int maskOfName(String name) {
        switch (name) {
            case "Map": return MAP;
            case "DiscoverFeed": return STORIES;
            case "Spotlight":
            case "SEARCH_V2_FIFTH_TAB_MAIN_PAGE_TYPE": return SPOTLIGHT;
            default: return 0;
        }
    }

    /** Redirects a removed destination to the next visible page in swipe direction. */
    public static synchronized Object redirect(Object gesture, Object from, Object to) {
        if (to == null) return null;
        String target = to.toString();
        pages.put(target, to);
        if (from != null) pages.put(from.toString(), from);
        int mask = hidden;
        int index = order.indexOf(target);
        int step = direction(gesture, from, index);
        if ((mask & maskOfName(target)) == 0 || step == 0) {
            return to;
        }
        for (int i = index + step; i >= 0 && i < order.size(); i += step) {
            String name = order.get(i);
            Object page = pages.get(name);
            if ((mask & maskOfName(name)) == 0 && page != null) {
                return page;
            }
        }
        return from != null ? from : to;
    }

    private static int direction(Object gesture, Object from, int target) {
        String name = String.valueOf(gesture);
        if (name.equals("LEFT_TO_RIGHT")) return -1;
        if (name.equals("RIGHT_TO_LEFT")) return 1;
        return from == null ? 0 : Integer.signum(target - order.indexOf(from.toString()));
    }

    private static boolean moves(Object transition) {
        if (transition == null) return false;
        Matcher ends = ENDS.matcher(transition.toString());
        if (!ends.find()) return true;
        boolean removed = (hidden & maskOfName(ends.group(2))) != 0;
        return !removed && !ends.group(1).equals(ends.group(2));
    }

    /** Drops a transition that stays on its page or ends on a removed tab. */
    public static synchronized Collection<?> moving(Collection<?> transitions) {
        if (transitions == null || transitions.isEmpty()) return transitions;
        List<Object> kept = new ArrayList<>();
        for (Object transition : transitions) {
            if (moves(transition)) kept.add(transition);
        }
        return kept.size() == transitions.size() ? transitions : kept;
    }
}
