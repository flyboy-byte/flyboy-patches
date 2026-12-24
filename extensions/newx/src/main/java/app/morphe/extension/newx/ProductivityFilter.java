/*
 * Flyboy Patches - standalone productivity helpers for X (NewX).
 * Adapted from crimera/piko (GPL-3.0, commit 969c49f) without settings UI or piko-library.
 * Pure Java (no android.* imports) so unit tests run directly with javac + JUnit.
 */
package app.morphe.extension.newx;

import java.net.URL;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Runtime-configurable productivity filters for X (NewX), wired to FlyboyXSettings on app start.
 * Every method fails open: unexpected input or any error leaves X's original value untouched.
 */
@SuppressWarnings("unused")
public final class ProductivityFilter {
    @FunctionalInterface
    public interface BoolProvider {
        boolean get(String key, boolean fallback);
    }

    @FunctionalInterface
    public interface StringProvider {
        String get(String key, String fallback);
    }

    private static final String FOR_YOU = "ForYou";
    private static final String DISCOVER_MORE_ENTRY_ID = "tweetdetailrelatedtweets";
    private static final String VIDEOS_FOR_YOU_PREFIX = "video-carousel-";
    private static final String URL_ENTITY_PREFIX = "UrlEntity(";

    private static volatile BoolProvider boolProvider;
    private static volatile StringProvider stringProvider;
    private static volatile String cachedKeywordsRaw;
    private static volatile String[] cachedKeywords;

    private ProductivityFilter() {
    }

    /** Connects FlyboyXSettings once per process (no android.* dependency here). */
    public static void setConfigSource(BoolProvider bools, StringProvider strings) {
        boolProvider = bools;
        stringProvider = strings;
        invalidateKeywordsCache();
    }

    public static void invalidateKeywordsCache() {
        cachedKeywordsRaw = null;
        cachedKeywords = null;
    }

    private static boolean boolSetting(String key, boolean fallback) {
        BoolProvider p = boolProvider;
        if (p == null) return fallback;
        try {
            return p.get(key, fallback);
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static String stringSetting(String key, String fallback) {
        StringProvider p = stringProvider;
        if (p == null) return fallback;
        try {
            return p.get(key, fallback);
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    // Patch-time installation stubs (flipped to return true by each corresponding patch).
    public static boolean installedNavTabs() { return false; }
    public static boolean installedGrokDrawer() { return false; }
    public static boolean installedForYou() { return false; }
    public static boolean installedNewPostsPill() { return false; }
    public static boolean installedSpacesBar() { return false; }
    public static boolean installedCanonicalUrls() { return false; }
    public static boolean installedShareTracking() { return false; }
    public static boolean installedPremiumUpsell() { return false; }
    public static boolean installedVideoScroll() { return false; }

    /** Patch-time stub flipped to {@code true} by "NewX: Hide ads and timeline slop". */
    public static boolean hideSlopEnabled() { return false; }

    /** Patch-time stub flipped to {@code true} by "NewX: Filter posts by keyword". */
    public static boolean hideKeywordsEnabled() { return false; }

    /** Patch-time stub returning comma-separated default blocked keywords from the patch option. */
    public static String blockedKeywordsCsv() { return ""; }

    /** Patch-time stub returning post text for {@code UrtTimelinePost} items, or {@code null}. */
    public static String getPostText(Object item) { return null; }

    /**
     * Removes the algorithmic "For You" tab from the home tab route array when enabled.
     */
    public static Object hideForYouTab(Object elements) {
        if (!boolSetting("hide_for_you_tab", true)) return elements;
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
     * Strips X's share tracking parameters (s= and a=) from x.com / twitter.com URLs when enabled.
     */
    public static String stripTrackingParams(String urlString) {
        if (urlString == null || !boolSetting("strip_share_tracking", true)) return urlString;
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
     * Filters promoted ads, "Who to follow", "Discover more", "Videos for you", AI-disclosed
     * posts, and keyword blocks from NewX timelines according to Flyboy X Settings.
     */
    public static Object filterTimelineItems(Object timelineItems) {
        boolean slopInstalled = hideSlopEnabled();
        boolean hideAds = slopInstalled && boolSetting("hide_ads", true);
        boolean hideWtf = slopInstalled && boolSetting("hide_who_to_follow", true);
        boolean hideDiscover = slopInstalled && boolSetting("hide_discover_more", true);
        boolean hideVideos = slopInstalled && boolSetting("hide_videos_for_you", true);
        boolean hideAi = slopInstalled && boolSetting("hide_ai_disclosed", true);

        boolean kwInstalled = hideKeywordsEnabled();
        String defaultCsv = kwInstalled ? blockedKeywordsCsv() : "";
        boolean hideKeywords = kwInstalled && boolSetting("hide_keywords", !defaultCsv.trim().isEmpty());
        String[] keywords = hideKeywords ? getBlockedKeywords(defaultCsv) : null;

        return filterTimelineItems(
                timelineItems,
                hideAds, hideWtf, hideDiscover, hideVideos, hideAi,
                hideKeywords, keywords
        );
    }

    static Object filterTimelineItems(
            Object timelineItems,
            boolean hideSlop,
            boolean hideKeywords,
            String[] keywords
    ) {
        return filterTimelineItems(
                timelineItems,
                hideSlop, hideSlop, hideSlop, hideSlop, hideSlop,
                hideKeywords, keywords
        );
    }

    static Object filterTimelineItems(
            Object timelineItems,
            boolean hideAds,
            boolean hideWtf,
            boolean hideDiscover,
            boolean hideVideos,
            boolean hideAi,
            boolean hideKeywords,
            String[] keywords
    ) {
        boolean anySlop = hideAds || hideWtf || hideDiscover || hideVideos || hideAi;
        boolean activeKw = hideKeywords && keywords != null && keywords.length > 0;
        if ((!anySlop && !activeKw) || !(timelineItems instanceof List<?>)) {
            return timelineItems;
        }
        try {
            List<?> items = (List<?>) timelineItems;
            if (items.isEmpty()) return timelineItems;
            List<Object> kept = new ArrayList<>(items.size());
            boolean changed = false;
            for (Object item : items) {
                boolean drop = anySlop && shouldDropTimelineItem(item, hideAds, hideWtf, hideDiscover, hideVideos, hideAi);
                if (!drop && activeKw) {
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

    private static String[] getBlockedKeywords(String defaultCsv) {
        String raw = stringSetting("blocked_keywords", defaultCsv);
        if (raw == null) raw = "";
        if (raw.equals(cachedKeywordsRaw) && cachedKeywords != null) {
            return cachedKeywords;
        }
        String[] parsed = parseKeywords(raw);
        cachedKeywordsRaw = raw;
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
     * list via Kotlin data-class {@code toString()} output when canonical URLs are enabled.
     */
    public static String resolveCanonicalCardUrl(Object post, String cardUrl) {
        if (post == null || cardUrl == null || !boolSetting("canonical_urls", true)) return cardUrl;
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

    private static boolean shouldDropTimelineItem(
            Object item,
            boolean hideAds,
            boolean hideWtf,
            boolean hideDiscover,
            boolean hideVideos,
            boolean hideAi
    ) {
        if (item == null) return false;
        String text = item.toString();
        if (hideAds) {
            if (text.startsWith("UrtTimelineRtbImageAd(")) return true;
            if (hasNonNullField(text, "promotedMetadata=")) return true;
        }
        if (hideAi && text.contains("hasAiGeneratedDisclosure=true")) return true;
        if (text.startsWith("UrtTimelineModule(")) {
            if (hideDiscover && text.contains("entryId=" + DISCOVER_MORE_ENTRY_ID)) return true;
            if (hideVideos && text.contains("entryId=" + VIDEOS_FOR_YOU_PREFIX)) return true;
            if (hideWtf && (text.contains("entryId=who-to-follow")
                    || text.contains("entryId=who-to-subscribe")
                    || text.contains("component=suggest_who_to_follow"))) {
                return true;
            }
        }
        return false;
    }

    /**
     * Removes navigation tabs (Grok, Spaces, Communities) according to individual toggles.
     * Grok defaults to visible (false) so Grok bot remains accessible until flipped off.
     */
    public static Map<Object, Object> filterNavTabs(Map<Object, Object> tabData) {
        return filterNavTabs(
                tabData,
                boolSetting("hide_grok_tab", false),
                boolSetting("hide_spaces_tab", true),
                boolSetting("hide_communities_tab", true)
        );
    }

    static Map<Object, Object> filterNavTabs(
            Map<Object, Object> tabData,
            boolean hideGrok,
            boolean hideSpaces,
            boolean hideCommunities
    ) {
        if (tabData == null || tabData.size() <= 1 || (!hideGrok && !hideSpaces && !hideCommunities)) {
            return tabData;
        }
        try {
            Map<Object, Object> filtered = new LinkedHashMap<>(tabData.size());
            boolean changed = false;
            for (Map.Entry<Object, Object> entry : tabData.entrySet()) {
                Object key = entry.getKey();
                String name = key == null ? "" : key.toString();
                boolean drop = (hideGrok && "GROK".equals(name))
                        || (hideSpaces && "SPACES".equals(name))
                        || (hideCommunities && "COMMUNITIES".equals(name));
                if (drop) {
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
