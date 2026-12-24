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
import java.util.Locale;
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
    private static final String URL_ENTITY_PREFIX = "UrlEntity(";
    private static final Set<String> HIDDEN_NAV_TABS = Collections.unmodifiableSet(
            new HashSet<>(Arrays.asList("GROK", "SPACES", "COMMUNITIES")));
    private static volatile String[] cachedKeywords;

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

    /** Patch-time stub flipped to {@code true} by "NewX: Hide ads and timeline slop". */
    public static boolean hideSlopEnabled() {
        return false;
    }

    /** Patch-time stub flipped to {@code true} by "NewX: Filter posts by keyword". */
    public static boolean hideKeywordsEnabled() {
        return false;
    }

    /** Patch-time stub returning comma-separated blocked keywords from the patch option. */
    public static String blockedKeywordsCsv() {
        return "";
    }

    /** Patch-time stub returning post text for {@code UrtTimelinePost} items, or {@code null}. */
    public static String getPostText(Object item) {
        return null;
    }

    /**
     * Filters promoted ads, "Who to follow", "Discover more", "Videos for you", AI-disclosed
     * posts, and optional patch-time keyword blocks from NewX timelines.
     */
    public static Object filterTimelineItems(Object timelineItems) {
        boolean hideSlop = hideSlopEnabled();
        boolean hideKeywords = hideKeywordsEnabled();
        if (!hideSlop && !hideKeywords) return timelineItems;
        String[] keywords = hideKeywords ? getBlockedKeywords() : null;
        return filterTimelineItems(timelineItems, hideSlop, hideKeywords, keywords);
    }

    static Object filterTimelineItems(
            Object timelineItems,
            boolean hideSlop,
            boolean hideKeywords,
            String[] keywords
    ) {
        if ((!hideSlop && (!hideKeywords || keywords == null || keywords.length == 0))
                || !(timelineItems instanceof List<?>)) {
            return timelineItems;
        }
        try {
            List<?> items = (List<?>) timelineItems;
            if (items.isEmpty()) return timelineItems;
            List<Object> kept = new ArrayList<>(items.size());
            boolean changed = false;
            for (Object item : items) {
                boolean drop = hideSlop && shouldDropTimelineItem(item);
                if (!drop && hideKeywords && keywords != null && keywords.length > 0) {
                    String text = getPostText(item);
                    if (text != null && matchesBlockedKeyword(text, keywords)) {
                        drop = true;
                    }
                }
                if (drop) {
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

    private static String[] getBlockedKeywords() {
        String[] cached = cachedKeywords;
        if (cached != null) return cached;
        String[] parsed = parseKeywords(blockedKeywordsCsv());
        cachedKeywords = parsed;
        return parsed;
    }

    static String[] parseKeywords(String csv) {
        if (csv == null || csv.trim().isEmpty()) return new String[0];
        List<String> terms = new ArrayList<>();
        for (String raw : csv.split("[,\\r\\n]+")) {
            String trimmed = raw.trim().toLowerCase(Locale.ROOT);
            if (!trimmed.isEmpty()) {
                terms.add(trimmed);
            }
        }
        return terms.toArray(new String[0]);
    }

    /**
     * Case-insensitive match against normalized lowercase terms. Pure word terms match on word
     * boundaries so e.g. "ai" won't hide "wait"; phrases or symbols match as substrings.
     */
    static boolean matchesBlockedKeyword(String text, String[] keywords) {
        if (text == null || text.isEmpty() || keywords == null || keywords.length == 0) {
            return false;
        }
        String lower = text.toLowerCase(Locale.ROOT);
        for (String term : keywords) {
            if (term == null || term.isEmpty()) continue;
            if (isWordOnly(term)) {
                if (containsWholeWord(lower, term)) return true;
            } else if (lower.contains(term)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isWordOnly(String term) {
        for (int i = 0; i < term.length(); i++) {
            char c = term.charAt(i);
            if (!Character.isLetterOrDigit(c) && c != '_') return false;
        }
        return true;
    }

    private static boolean containsWholeWord(String text, String word) {
        int len = word.length();
        int idx = text.indexOf(word);
        while (idx >= 0) {
            boolean startOk = idx == 0 || !isWordChar(text.charAt(idx - 1));
            int end = idx + len;
            boolean endOk = end == text.length() || !isWordChar(text.charAt(end));
            if (startOk && endOk) return true;
            idx = text.indexOf(word, idx + 1);
        }
        return false;
    }

    private static boolean isWordChar(char c) {
        return Character.isLetterOrDigit(c) || c == '_';
    }

    /**
     * Resolves shortened card {@code t.co} URLs through the contextual post's {@code UrlEntity}
     * list via Kotlin data-class {@code toString()} output. Fails open and returns {@code cardUrl}.
     */
    public static String resolveCanonicalCardUrl(Object post, String cardUrl) {
        if (post == null || cardUrl == null) return cardUrl;
        try {
            String canonicalPost = extractFieldValue(post.toString(), "canonicalPost");
            if (canonicalPost == null) return cardUrl;
            String entityList = extractFieldValue(canonicalPost, "entityList");
            if (entityList == null) return cardUrl;
            String urls = extractFieldValue(entityList, "urls");
            if (urls == null) return cardUrl;

            for (int start = urls.indexOf(URL_ENTITY_PREFIX);
                 start >= 0;
                 start = urls.indexOf(URL_ENTITY_PREFIX, start + URL_ENTITY_PREFIX.length())) {
                String entity = urls.substring(start);
                String shortUrl = extractFieldValue(entity, "url");
                if (!cardUrl.equals(shortUrl)) continue;
                String expandedUrl = extractFieldValue(entity, "expandedUrl");
                return expandedUrl == null ? cardUrl : expandedUrl;
            }
            return cardUrl;
        } catch (Throwable ignored) {
            return cardUrl;
        }
    }

    private static String extractFieldValue(String text, String fieldName) {
        if (text == null || fieldName == null) return null;
        String prefix = fieldName + "=";
        int start = text.indexOf(prefix);
        if (start < 0) return null;
        start += prefix.length();
        if (start >= text.length()) return null;

        int open = openingBracket(text, start);
        int end;
        if (open >= 0) {
            char opening = text.charAt(open);
            char closing = opening == '(' ? ')' : ']';
            int depth = 1;
            end = -1;
            for (int i = open + 1; i < text.length(); i++) {
                char c = text.charAt(i);
                if (c == opening) {
                    depth++;
                } else if (c == closing && --depth == 0) {
                    end = i + 1;
                    break;
                }
            }
            if (end < 0) return null;
        } else {
            end = text.length();
            for (char delimiter : new char[]{',', ')', ']'}) {
                int found = text.indexOf(delimiter, start);
                if (found >= 0 && found < end) end = found;
            }
        }
        String trimmed = text.substring(start, end).trim();
        return trimmed.isEmpty() || "null".equals(trimmed) ? null : trimmed;
    }

    private static int openingBracket(String text, int start) {
        char first = text.charAt(start);
        if (first == '[') return start;
        if (!Character.isLetter(first)) return -1;
        int i = start + 1;
        while (i < text.length() && isWordChar(text.charAt(i))) i++;
        return i < text.length() && text.charAt(i) == '(' ? i : -1;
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
