/*
 * Copyright 2026 Hushfacebook contributors
 * https://github.com/SysAdminDoC/Hushfacebook
 *
 * Modified for Flyboy Patches, 2026: only what an answer's title rule needs is kept (the rule
 * holder, the title and the JSON text readers). The advanced-search syntax, its request rewriting
 * and its button are not part of this build. The word list comes from FlyboySettings.
 */
package app.morphe.extension.facebook.ads;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import app.morphe.extension.facebook.settings.FlyboySettings;

/** Title rules for Marketplace answers: a listing whose title holds a word on the list is dropped. */
final class MarketplaceSearchSyntax {
    /** Why a result left, as the counter tells it. */
    static final String REMOVED = "listings outside the title rules";

    /** Starts every reason a title rule gives. */
    static final String RULE = "rule: ";

    /** The key of a listing's title in an answer. */
    static final String LISTING_TITLE = "marketplace_listing_title";

    private static final int MAX_WORDS = 200;

    private MarketplaceSearchSyntax() {
    }

    /** The rules answers are filtered by right now, or null when the word list is off or empty. */
    @Nullable
    static Filter active() {
        if (!FlyboySettings.get(FlyboySettings.HIDE_TITLES, true)) return null;
        List<String> words = new ArrayList<>();
        for (String raw : FlyboySettings.words(FlyboySettings.TITLE_WORDS, FlyboySettings.DEFAULT_TITLE_WORDS)) {
            String phrase = normalized(raw);
            if (!phrase.isEmpty() && !words.contains(phrase) && words.size() < MAX_WORDS) words.add(phrase);
        }
        return words.isEmpty() ? null : new Filter(words);
    }

    /** The rules of one answer: whole words and phrases a title mustn't hold. */
    static final class Filter {
        final List<String> excluded;
        /** Kept for the answer reader, which asks; place rules are not part of this build. */
        final List<String> places = Collections.emptyList();

        Filter(List<String> excluded) {
            this.excluded = Collections.unmodifiableList(excluded);
        }

        /** Why [title] leaves the results, or null when it keeps to every rule. */
        @Nullable
        String broken(String title, @Nullable String location) {
            // Words are matched whole, so "sex" is not found in "Essex" or "Sussex".
            String text = squashed(" " + title + " ");
            for (String phrase : excluded) {
                if (text.contains(" " + phrase + " ")) return RULE + "title has a listed word";
            }
            return null;
        }

        String describe() {
            return excluded.size() + " words";
        }
    }

    /** An unquoted term as a rule: {@link #squashed} with no space at either end. */
    static String normalized(String phrase) {
        return squashed(phrase).trim();
    }

    /** [text] lower-cased, with each run of anything but letters and digits made one space. */
    static String squashed(String text) {
        StringBuilder out = new StringBuilder(text.length());
        boolean gap = false;
        String lower = text.toLowerCase(Locale.ROOT);
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            if (Character.isLetterOrDigit(c)) {
                if (gap) out.append(' ');
                gap = false;
                out.append(c);
            } else {
                gap = true;
            }
        }
        if (gap) out.append(' ');
        return out.toString();
    }

    /** Where the listing of [result] is. Not read in this build. */
    @Nullable
    static String location(String s, MarketplaceSearchAds.Value result) {
        return null;
    }

    /**
     * The title of [result], an edge of a list of results: its {@code marketplace_listing_title}
     * string (or that object's {@code text}), found through objects only. Null when the edge
     * carries none, and a result with no title keeps its place.
     */
    @Nullable
    static String title(String s, MarketplaceSearchAds.Value result) {
        return titleOf(s, result, 0);
    }

    @Nullable
    private static String titleOf(String s, MarketplaceSearchAds.Value value, int depth) {
        if (value.kind != '{' || depth > 6) return null;
        for (int i = 0; i < value.items.size(); i++) {
            MarketplaceSearchAds.Value child = value.items.get(i);
            if (LISTING_TITLE.equals(s.substring(value.names.get(i)[0], value.names.get(i)[1]))) {
                MarketplaceSearchAds.Value text = child.kind == '{' ? child.member(s, "text") : child;
                if (text != null && text.kind == '"') {
                    String found = Json.unescape(s, text.start + 1, text.end - 1);
                    if (!found.isEmpty()) return found;
                }
            }
        }
        for (MarketplaceSearchAds.Value child : value.items) {
            String found = titleOf(s, child, depth + 1);
            if (found != null) return found;
        }
        return null;
    }

    /** JSON strings, as much as a title needs. */
    static final class Json {
        private Json() {
        }

        /** The text of the JSON string body between [start] and [end] of [s]. */
        static String unescape(String s, int start, int end) {
            StringBuilder out = new StringBuilder(end - start);
            for (int i = start; i < end; i++) {
                char c = s.charAt(i);
                if (c != '\\' || i + 1 >= end) {
                    out.append(c);
                    continue;
                }
                char e = s.charAt(++i);
                switch (e) {
                    case 'n': out.append('\n'); break;
                    case 't': out.append('\t'); break;
                    case 'r': out.append('\r'); break;
                    case 'b': out.append('\b'); break;
                    case 'f': out.append('\f'); break;
                    case 'u':
                        if (i + 4 < end) {
                            try {
                                out.append((char) Integer.parseInt(s.substring(i + 1, i + 5), 16));
                                i += 4;
                                break;
                            } catch (NumberFormatException notHex) {
                                // Falls through to the letter as it is.
                            }
                        }
                        out.append(e);
                        break;
                    default: out.append(e);
                }
            }
            return out.toString();
        }
    }
}
