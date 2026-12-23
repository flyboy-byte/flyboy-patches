/*
 * Copyright 2026 Hushfacebook contributors
 * https://github.com/SysAdminDoC/Hushfacebook
 *
 * Modified for Flyboy Patches, 2026: the settings, diagnostics, search syntax, filter button and
 * listing-date parts are left out; the switches come from FlyboySettings; a title word list
 * is read from answers that carry listings, and ads are taken out of the feed's answers as well as
 * search's. The request side (ads-only queries held back, ad
 * variables set), the video-ad hook and the answer hooks follow Hushfacebook's.
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */
package app.morphe.extension.facebook.ads;

import androidx.annotation.Nullable;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

import app.morphe.extension.facebook.settings.FlyboySettings;
import app.morphe.extension.facebook.shim.DiagnosticCategory;
import app.morphe.extension.facebook.shim.FamilyNames;
import app.morphe.extension.facebook.shim.FeedFilterCounters;
import app.morphe.extension.facebook.shim.HookStatus;
import app.morphe.extension.facebook.shim.Logger;

/**
 * Keeps ads and unwanted titles out of Marketplace: the feed's query is asked to skip ads, ads-only
 * queries aren't sent, ads that come back among search results leave the answer, a video ad isn't
 * drawn, and listings whose title holds a word on the person's list leave search and feed answers.
 * Every hook fails open: a switch off, a body it can't read, or any failure leaves Facebook's own.
 */
public final class MarketplaceAdFilter {
    static final String ROUTE = "Marketplace ads";
    static final String SOURCE = "MarketplaceAdFilter";
    static final String PREFIX = "Marketplace ads: ";
    static final String RELAY = "RelayFBNetwork_";
    static final String MARKETPLACE = "Marketplace";
    static final String READABLE_MAP = "com.facebook.react.bridge.ReadableMap";
    static final String TRACKING_NAME = "trackingName";
    static final String VARIABLES = "variables";

    static final String[] ADS_ONLY_QUERIES = {
            "MarketplaceHomeFeedAdsQueryRendererQuery",
            "MarketplaceHomeFeedAdsPaginationQuery",
            "MarketplaceHomeFeedBoostedListingAdsQuery",
            "MarketplaceHomeFeedBoostedListingAdsPaginationQuery",
    };

    /** Home feed themed ad rows found by Hushfacebook v0.29.0 (not listed in Facebook's own array). */
    static final String[] THEMED_ADS_QUERIES = {
            "MarketplaceHomeFeedThemedAdsFetch",
            "MarketplaceHomeFeedAdsThemedQuery",
    };

    /** "Ads" as a whole camel-case word (matches ...AdsQuery, not ...Loads or ...Uploads). */
    private static final Pattern ADS_WORD = Pattern.compile("Ads(?![a-z])");

    /** Extra feed/highlights/cache query markers found by Hushfacebook v0.29.0. */
    static final String LOCAL_FEED = "LocalFeed";
    static final String HIGHLIGHTS = "SurfaceHighlights";
    static final String CACHE_CHECK = "MarketplaceClientCacheInvalidationQuery";

    /** The queries that fill a listing page's ad rows. Their names are only in Facebook's JavaScript bundle. */
    static final String[] LISTING_ADS_QUERIES = {
            "MarketplaceProductDetailsPageRelatedAdsDetailQuery",
            "MarketplacePDPBoostedListingAdsQuery",
            "MarketplacePDPPersonalizedAdsQuery",
    };

    /** The variables of the feed's query that ask the server to leave its ads out. */
    static final String[] SKIP_VARIABLES = {
            "shouldSkipAdRequest",
            "shouldSkipBoostedListingAdRequest",
    };

    static final String SEEN = "Marketplace request seen";
    static final String HELD_BACK = "ads-only query held back";
    static final String SKIPPED = "feed query asked to skip ads";
    static final String VIDEO_AD = "video ad";
    static final String NOT_DRAWN = "video ad not drawn";
    static final String SEARCH = "Search";
    static final String TYPEAHEAD = "Typeahead";
    static final String MUTATION = "Mutation";
    static final String SEARCH_ANSWER = "Marketplace answer";

    /** Answers being read, by the Networking module's record of their request. */
    private static final Map<Object, MarketplaceSearchAds.Answer> answers = new WeakHashMap<>();

    /** A body longer than this is sent as it is, unread. Relay's are a few kilobytes. */
    static final int MAX_BODY_CHARS = 512 * 1024;
    static final int LOGGED_ONE_BY_ONE = 40;
    static final int SUMMED_UP_BY = 50;

    @Nullable
    private static volatile Method getString;
    private static volatile boolean lookedUp;
    private static final AtomicInteger lines = new AtomicInteger();

    private MarketplaceAdFilter() {
    }

    /**
     * What the hooks have done since Facebook started, for the settings dialog. A first line of zero
     * after browsing Marketplace means the request hook isn't running in this build.
     */
    public static String activity() {
        return "Marketplace requests checked: " + FeedFilterCounters.count(SEEN)
                + "\nAd-only requests blocked: " + FeedFilterCounters.count(HELD_BACK)
                + "\nFeed requests told to skip ads: " + FeedFilterCounters.count(SKIPPED)
                + "\nAds removed from results: " + FeedFilterCounters.count(MarketplaceSearchAds.REMOVED)
                + "\nVideo ads not drawn: " + FeedFilterCounters.count(NOT_DRAWN)
                + "\nListings hidden by your words: " + FeedFilterCounters.count(MarketplaceSearchSyntax.REMOVED)
                + "\nListings hidden by fake/free price: " + FeedFilterCounters.count(MarketplacePrices.REMOVED_PRICES)
                + "\nListings hidden by blocked seller: " + FeedFilterCounters.count(MarketplaceSellers.REMOVED_SELLERS);
    }

    /**
     * Injection point, in Facebook's React Native Networking module right after it reads a POST
     * request's text body out of the request data. Answers the body to send, null to have the
     * module refuse the request. Never throws.
     */
    @Nullable
    public static String requestBody(@Nullable String body, @Nullable Object data) {
        try {
            if (body == null || data == null) return body;
            String query = marketplaceQuery(trackingName(data));
            if (query == null) return body;
            FeedFilterCounters.removed(ROUTE, 1, SEEN);
            boolean on = FlyboySettings.get(FlyboySettings.HIDE_SPONSORED, true);
            if (searchQuery(trackingName(data)) != null) {
                int[] vars = variablesParameter(body);
                if (vars != null) {
                    Decoded decoded = Decoded.of(body, vars[0], vars[1]);
                    if (decoded != null) {
                        MarketplacePrices.searched(
                                new String(decoded.bytes, 0, decoded.length, java.nio.charset.StandardCharsets.UTF_8),
                                true);
                    }
                }
            }
            String heldBack = heldBack(query);
            if (heldBack != null) {
                if (!on) return body;
                FeedFilterCounters.removed(ROUTE, 1, HELD_BACK);
                log("held back " + query + ", " + heldBack + ".");
                return null;
            }
            Rewrite rewrite = skipAds(body, on);
            if (rewrite.body != body) FeedFilterCounters.removed(ROUTE, 1, SKIPPED);
            log(query + " " + rewrite.note);
            return rewrite.body;
        } catch (Throwable failure) {
            HookStatus.threw(FamilyNames.SPONSORED_MARKETPLACE, "Marketplace request", failure);
            return body;
        }
    }

    /**
     * Injection point, first thing in each of the two Litho components that draw a video ad in
     * Marketplace's feed. Answers true to have the component draw nothing. Never throws.
     */
    public static boolean hidesVideoAd() {
        try {
            if (!FlyboySettings.get(FlyboySettings.HIDE_SPONSORED, true)) return false;
            FeedFilterCounters.removed(ROUTE, 1, NOT_DRAWN);
            log("didn't draw a video ad.");
            return true;
        } catch (Throwable failure) {
            HookStatus.threw(FamilyNames.SPONSORED_MARKETPLACE, "Marketplace video ad", failure);
            return false;
        }
    }

    /**
     * Injection point, in the Tigon callbacks where a piece of a response's text goes to JavaScript.
     * Answers the text to pass on: an answer of search results or the feed with its ads and its
     * unwanted titles taken out, anything else as it came. Never throws.
     */
    @Nullable
    public static String responsePiece(@Nullable String piece, @Nullable String trackingName, @Nullable Object request) {
        MarketplaceSearchAds.Answer answer = null;
        try {
            if (piece == null || request == null) return piece;
            String query = readQuery(trackingName);
            if (query == null) return piece;
            synchronized (answers) {
                if (answers.containsKey(request)) {
                    answer = answers.get(request);
                } else {
                    answer = newAnswer(query);
                    answers.put(request, answer);
                }
            }
            return answer == null ? piece : answer.read(piece);
        } catch (Throwable failure) {
            HookStatus.threw(FamilyNames.SPONSORED_MARKETPLACE, SEARCH_ANSWER, failure);
            return answer != null ? answer.giveUp(piece) : piece;
        }
    }

    /** Injection point, where a response's whole text goes to JavaScript at its end. Never throws. */
    @Nullable
    public static String responseWhole(@Nullable String text, @Nullable String trackingName) {
        try {
            if (text == null) return text;
            String query = readQuery(trackingName);
            if (query == null) return text;
            MarketplaceSearchAds.Answer answer = newAnswer(query);
            if (answer == null) return text;
            String read = answer.read(text);
            String rest = answer.rest();
            return rest.isEmpty() ? read : read + rest;
        } catch (Throwable failure) {
            HookStatus.threw(FamilyNames.SPONSORED_MARKETPLACE, SEARCH_ANSWER, failure);
            return text;
        }
    }

    /**
     * Injection point, right before a response that came in pieces is reported complete. Answers
     * the text still waiting there for a payload to finish, as it came, or null when nothing waits.
     */
    @Nullable
    public static String responseEnd(@Nullable Object request) {
        try {
            if (request == null) return null;
            MarketplaceSearchAds.Answer answer;
            synchronized (answers) {
                answer = answers.remove(request);
            }
            return answer != null ? answer.end() : null;
        } catch (Throwable failure) {
            HookStatus.threw(FamilyNames.SPONSORED_MARKETPLACE, SEARCH_ANSWER, failure);
            return null;
        }
    }

    /** A new reading of an answer, or null when no switch asks for one. */
    @Nullable
    private static MarketplaceSearchAds.Answer newAnswer(String query) {
        // The feed is asked to skip its ads on the way out (skipAds). Its answers are checked as well,
        // for a build whose query no longer names those variables or a server that sends ads anyway.
        boolean search = searchQuery(RELAY + query) != null;
        boolean ads = FlyboySettings.get(search ? FlyboySettings.HIDE_SEARCH_ADS : FlyboySettings.HIDE_SPONSORED, true);
        MarketplaceSearchSyntax.Filter titles = MarketplaceSearchSyntax.active();
        boolean hideFakePrices = FlyboySettings.get(FlyboySettings.HIDE_FAKE_PRICES, true);
        boolean hideFreeListings = FlyboySettings.get(FlyboySettings.HIDE_FREE_LISTINGS, false);
        java.util.Set<String> blockedSellers = MarketplaceSellers.blockedIds();
        if (!ads && titles == null && !hideFakePrices && !hideFreeListings && blockedSellers.isEmpty()) return null;
        return new MarketplaceSearchAds.Answer(query, ads, titles, hideFakePrices, hideFreeListings, blockedSellers);
    }

    /**
     * The query's name when [trackingName] is a Marketplace query whose answer lists listings: a
     * search that can carry results, or the feed, a category or a browse page. Ads-only queries,
     * typeaheads, mutations and a listing's own page aren't read.
     */
    @Nullable
    static String readQuery(@Nullable String trackingName) {
        String query = marketplaceQuery(trackingName);
        if (query == null || query.contains(TYPEAHEAD) || query.endsWith(MUTATION) || ADS_WORD.matcher(query).find()) return null;
        if (searchQuery(trackingName) != null) return query;
        if (listingQuery(query)) return null;
        return query.contains("Feed") || query.contains("Category") || query.contains("Browse")
                || query.contains(LOCAL_FEED) || query.contains(HIGHLIGHTS) || CACHE_CHECK.equals(query) ? query : null;
    }

    @Nullable
    static String searchQuery(@Nullable String trackingName) {
        String query = marketplaceQuery(trackingName);
        if (query == null || !query.contains(SEARCH) || query.contains(TYPEAHEAD) || query.endsWith(MUTATION)) return null;
        return query;
    }

    /** Whether [query] is one a listing's own page sends. */
    static boolean listingQuery(String query) {
        return query.startsWith("MarketplacePDP") || query.startsWith("MarketplaceProductDetailsPage");
    }

    /** The query's name when [trackingName] is a Relay query of Marketplace's, else null. */
    @Nullable
    static String marketplaceQuery(@Nullable String trackingName) {
        if (trackingName == null || !trackingName.startsWith(RELAY + MARKETPLACE)) return null;
        return trackingName.substring(RELAY.length());
    }

    /** Why [query] isn't sent, for the log. Null for a query that goes out. */
    @Nullable
    static String heldBack(String query) {
        for (String ads : ADS_ONLY_QUERIES) {
            if (ads.equals(query)) return "one of the feed's ads-only queries";
        }
        for (String ads : THEMED_ADS_QUERIES) {
            if (ads.equals(query)) return "one of the home feed's themed ad queries";
        }
        for (String ads : LISTING_ADS_QUERIES) {
            if (ads.equals(query)) return "one of the listing page's ad rows";
        }
        if (query.startsWith("MarketplaceHomeFeed") && ADS_WORD.matcher(query).find()) {
            return "a home feed ads query";
        }
        return null;
    }

    /**
     * The request data's tracking name, read the way the Networking module reads it. Null when the
     * data holds none or isn't React Native's map.
     */
    @Nullable
    static String trackingName(Object data) throws ReflectiveOperationException {
        Method read = getString();
        if (read == null || !read.getDeclaringClass().isInstance(data)) return null;
        Object name = read.invoke(data, TRACKING_NAME);
        return name instanceof String ? (String) name : null;
    }

    @Nullable
    private static Method getString() {
        if (lookedUp) return getString;
        synchronized (MarketplaceAdFilter.class) {
            if (lookedUp) return getString;
            try {
                getString = Class.forName(READABLE_MAP).getMethod("getString", String.class);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError missing) {
                HookStatus.missingMember(FamilyNames.SPONSORED_MARKETPLACE, "method", READABLE_MAP, "getString");
            }
            lookedUp = true;
            return getString;
        }
    }

    /** A body to send and a note on what was done, for the log. */
    static final class Rewrite {
        final String body;
        final String note;

        Rewrite(String body, String note) {
            this.body = body;
            this.note = note;
        }
    }

    /**
     * [body] with each of {@link #SKIP_VARIABLES} its variables name at their top level as false or
     * null set to true, when [on]. The same string when nothing changes, and every byte outside
     * those values as it was.
     */
    static Rewrite skipAds(String body, boolean on) {
        if (body.length() > MAX_BODY_CHARS) return new Rewrite(body, "went out unread, its body is too long.");
        int[] value = variablesParameter(body);
        if (value == null) return new Rewrite(body, "went out as it was, it names no variables.");
        Decoded decoded = Decoded.of(body, value[0], value[1]);
        if (decoded == null) return new Rewrite(body, "went out as it was, its variables can't be read.");
        List<Member> members = Json.members(decoded.bytes, decoded.length);
        if (members == null) return new Rewrite(body, "went out as it was, its variables aren't a JSON object.");

        List<String> found = new ArrayList<>();
        List<Member> toSet = new ArrayList<>();
        for (String name : SKIP_VARIABLES) {
            Member member = null;
            for (Member candidate : members) {
                if (!candidate.named(decoded.bytes, name)) continue;
                if (member != null) return new Rewrite(body, "went out as it was, it names " + name + " twice.");
                member = candidate;
            }
            if (member == null) continue;
            String was = member.literal(decoded.bytes);
            found.add(name + " " + (was == null ? "not a boolean" : was));
            if ("false".equals(was) || "null".equals(was)) toSet.add(member);
        }
        if (found.isEmpty()) return new Rewrite(body, "went out as it was, it names neither ad variable.");
        String seen = String.join(", ", found);
        if (!on) return new Rewrite(body, "went out as it was, the switch is off (" + seen + ").");
        if (toSet.isEmpty()) return new Rewrite(body, "went out as it was (" + seen + ").");

        // Back to front, so each value's place in the body stays where it was found.
        StringBuilder edited = new StringBuilder(body);
        for (int i = toSet.size() - 1; i >= 0; i--) {
            Member member = toSet.get(i);
            edited.replace(decoded.from[member.valueStart], decoded.endOf(member.valueEnd), "true");
        }
        return new Rewrite(edited.toString(), "asked to skip its ads (" + seen + ", now true).");
    }

    /**
     * Where the value of the one {@code variables} parameter of a form-encoded body starts and
     * ends. Null when the body names none, or names it more than once.
     */
    @Nullable
    static int[] variablesParameter(String body) {
        int[] found = null;
        int at = 0;
        while (at <= body.length()) {
            int end = body.indexOf('&', at);
            if (end < 0) end = body.length();
            int equals = at + VARIABLES.length();
            if (equals < end && body.charAt(equals) == '=' && body.startsWith(VARIABLES, at)) {
                if (found != null) return null;
                found = new int[] {equals + 1, end};
            }
            at = end + 1;
        }
        return found;
    }

    /**
     * A form value's bytes after percent-decoding, with where each byte starts in the body. JSON's
     * own characters are all ASCII and a UTF-8 sequence never holds an ASCII byte, so the JSON can be
     * read from the bytes as they are.
     */
    static final class Decoded {
        final byte[] bytes;
        final int[] from;
        final int length;
        /** Where the value ends in the body. */
        final int end;

        private Decoded(byte[] bytes, int[] from, int length, int end) {
            this.bytes = bytes;
            this.from = from;
            this.length = length;
            this.end = end;
        }

        /** Where the byte at [index] starts in the body, or the value's end for the index past the last. */
        int endOf(int index) {
            return index >= length ? end : from[index];
        }

        /** The value between [start] and [end] of [body], or null when it's not well formed. */
        @Nullable
        static Decoded of(String body, int start, int end) {
            byte[] bytes = new byte[end - start];
            int[] from = new int[end - start];
            int length = 0;
            for (int i = start; i < end; ) {
                char c = body.charAt(i);
                if (c == '%') {
                    if (i + 2 >= end) return null;
                    int high = Character.digit(body.charAt(i + 1), 16);
                    int low = Character.digit(body.charAt(i + 2), 16);
                    if (high < 0 || low < 0) return null;
                    bytes[length] = (byte) (high << 4 | low);
                    from[length++] = i;
                    i += 3;
                } else if (c == '+') {
                    bytes[length] = ' ';
                    from[length++] = i++;
                } else if (c < 0x80) {
                    bytes[length] = (byte) c;
                    from[length++] = i++;
                } else {
                    // A form body is ASCII; anything else wasn't encoded the way this reads it.
                    return null;
                }
            }
            return new Decoded(bytes, from, length, end);
        }
    }

    /** A top-level member of a JSON object: where its name's text and its value lie in the bytes. */
    static final class Member {
        final int nameStart;
        final int nameEnd;
        final int valueStart;
        final int valueEnd;

        Member(int nameStart, int nameEnd, int valueStart, int valueEnd) {
            this.nameStart = nameStart;
            this.nameEnd = nameEnd;
            this.valueStart = valueStart;
            this.valueEnd = valueEnd;
        }

        /** Whether the member's name is exactly [name], written without escapes. */
        boolean named(byte[] bytes, String name) {
            if (nameEnd - nameStart != name.length()) return false;
            for (int i = 0; i < name.length(); i++) {
                if (bytes[nameStart + i] != name.charAt(i)) return false;
            }
            return true;
        }

        /** The value when it's true, false or null, else null. */
        @Nullable
        String literal(byte[] bytes) {
            for (String literal : new String[] {"true", "false", "null"}) {
                if (valueEnd - valueStart != literal.length()) continue;
                boolean same = true;
                for (int i = 0; i < literal.length() && same; i++) {
                    same = bytes[valueStart + i] == literal.charAt(i);
                }
                if (same) return literal;
            }
            return null;
        }
    }

    /** Just enough of a JSON reader to find an object's top-level members. */
    static final class Json {
        private Json() {
        }

        /** The members of the object [bytes] holds, or null when they don't hold exactly one object. */
        @Nullable
        static List<Member> members(byte[] bytes, int length) {
            List<Member> members = new ArrayList<>();
            int i = space(bytes, 0, length);
            if (i >= length || bytes[i] != '{') return null;
            i = space(bytes, i + 1, length);
            if (i < length && bytes[i] == '}') return space(bytes, i + 1, length) == length ? members : null;
            while (true) {
                if (i >= length || bytes[i] != '"') return null;
                int nameStart = i + 1;
                int nameEnd = stringEnd(bytes, i, length);
                if (nameEnd < 0) return null;
                i = space(bytes, nameEnd + 1, length);
                if (i >= length || bytes[i] != ':') return null;
                int valueStart = space(bytes, i + 1, length);
                int valueEnd = valueEnd(bytes, valueStart, length);
                if (valueEnd < 0) return null;
                members.add(new Member(nameStart, nameEnd, valueStart, valueEnd));
                i = space(bytes, valueEnd, length);
                if (i >= length) return null;
                if (bytes[i] == ',') {
                    i = space(bytes, i + 1, length);
                    continue;
                }
                if (bytes[i] == '}') return space(bytes, i + 1, length) == length ? members : null;
                return null;
            }
        }

        private static int space(byte[] bytes, int i, int length) {
            while (i < length && (bytes[i] == ' ' || bytes[i] == '\t' || bytes[i] == '\n' || bytes[i] == '\r')) i++;
            return i;
        }

        /** The index of the quote closing the string whose opening quote is at [open], or -1. */
        private static int stringEnd(byte[] bytes, int open, int length) {
            for (int i = open + 1; i < length; i++) {
                if (bytes[i] == '\\') i++;
                else if (bytes[i] == '"') return i;
            }
            return -1;
        }

        /** Where the value starting at [start] ends, exclusive, or -1. */
        private static int valueEnd(byte[] bytes, int start, int length) {
            if (start >= length) return -1;
            byte first = bytes[start];
            if (first == '"') {
                int close = stringEnd(bytes, start, length);
                return close < 0 ? -1 : close + 1;
            }
            if (first == '{' || first == '[') {
                int depth = 0;
                for (int i = start; i < length; i++) {
                    byte b = bytes[i];
                    if (b == '"') {
                        i = stringEnd(bytes, i, length);
                        if (i < 0) return -1;
                    } else if (b == '{' || b == '[') {
                        depth++;
                    } else if (b == '}' || b == ']') {
                        if (--depth == 0) return i + 1;
                    }
                }
                return -1;
            }
            int i = start;
            while (i < length && bytes[i] != ',' && bytes[i] != '}' && bytes[i] != ']' && bytes[i] != ' '
                    && bytes[i] != '\t' && bytes[i] != '\n' && bytes[i] != '\r') {
                i++;
            }
            return i > start ? i : -1;
        }
    }

    /** One line per request for the first {@link #LOGGED_ONE_BY_ONE}, then one per {@link #SUMMED_UP_BY}. */
    private static void log(String line) {
        int count = lines.incrementAndGet();
        if (count <= LOGGED_ONE_BY_ONE) {
            Logger.diagnosticDebug(DiagnosticCategory.FEED_AND_NAVIGATION, SOURCE, () -> PREFIX + line);
        } else if (count % SUMMED_UP_BY == 0) {
            Logger.diagnosticDebug(DiagnosticCategory.FEED_AND_NAVIGATION, SOURCE,
                    () -> PREFIX + count + " Marketplace requests so far. The last one: " + line);
        }
    }

    /** Forgets the line counts and the answers being read, as a new process would. */
    static void forget() {
        lines.set(0);
        MarketplaceSearchAds.forget();
        synchronized (answers) {
            answers.clear();
        }
    }
}
