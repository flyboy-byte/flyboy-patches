/*
 * Flyboy Patches - standalone productivity & anti-slop helpers for Instagram.
 * Adapted from SysAdminDoc/HushGram (GPL-3.0, commit b7498a4, v0.0.26) without settings UI bloat.
 */
package app.morphe.extension.instagram;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Hardcoded, patch-time productivity and anti-slop filters for Instagram.
 * Every method fails open: unexpected input or any error leaves Instagram's value untouched.
 */
@SuppressWarnings("unused")
public final class ProductivityFilter {
    private static final String REELS_TAB = "CLIPS";
    private static final String HOME_TAB = "FEED";
    private static final String FOLLOWING_FEED = "FOLLOWING";
    private static final String FOR_YOU_FEED = "BLENDED_FOR_YOU";

    private static final Pattern BLOCKED_WORDS_PATTERN = Pattern.compile(
            "\\b(sexy|nude|naked|lingerie|thong|porn|hentai|ecchi|oppai|nsfw|escort|fetish|bdsm|"
                    + "dildo|vibrator|sex\\s+toy|sex\\s+doll|adult\\s+toy|onlyfans|erotic|stripper|topless|busty)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Set<String> SLOP_FEED_UNITS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            // Reels carousels & immersive units
            "CLIPS_NETEGO", "IMMERSIVE_SEGUE_ITEM", "VIBES_IN_FEED_UNIT", "HATCH_IMMERSIVE_IN_FEED_UNIT",
            // Suggested posts & accounts
            "EXPLORE_STORY",
            "SUGGESTED_USERS", "SUGGESTED_TOP_ACCOUNTS", "SUGGESTED_PRODUCERS", "SUGGESTED_PRODUCERS_V2",
            "SUGGESTED_CLOSE_FRIENDS", "SUGGESTED_BUSINESSES", "SUGGESTED_SHOPS", "SUGGESTED_HASHTAGS",
            "SUGGESTED_SHAREABLE_LISTS", "FOLLOW_CHAIN_USERS", "TYA_SUGGESTIONS_IN_FEED_UNIT",
            // Threads units
            "THREADS_IN_FEED_UNIT", "TIFU_IN_EXPLORE", "EOF_TIFU", "KICKSTART_FEED_UNIT",
            "COMMUNITIES_IN_FEED_UNIT", "SMSL_IN_FEED_UNIT", "LIVE_CHAT_IN_FEED_UNIT", "SPORT_GAME_IN_FEED_UNIT",
            "THREADS_IN_FEED_UNIT_MUSE", "VERTICALS_IN_FEED_UNIT",
            // Surveys, story netego, shopping
            "FEED_SURVEY", "STORIES_NETEGO",
            "SHOPPING_RECOMMENDATION_UNIT", "PRODUCT_PIVOTS", "LIVE_SHOPPING_NETEGO"
    )));

    private static final Map<Class<?>, List<Field>> ENUM_FIELDS = new ConcurrentHashMap<>();
    private static final Map<Object, Boolean> EXPLORE_STATES = Collections.synchronizedMap(new WeakHashMap<>());

    private ProductivityFilter() {
    }

    /** Removes the Reels (CLIPS) tab from the bottom navigation bar list. */
    public static List<?> tabs(List<?> tabs) {
        if (tabs == null || tabs.isEmpty()) return tabs;
        try {
            List<Object> kept = new ArrayList<>(tabs.size());
            boolean removed = false;
            for (Object tab : tabs) {
                if (tab instanceof Enum<?> && REELS_TAB.equals(((Enum<?>) tab).name())) {
                    removed = true;
                    continue;
                }
                kept.add(tab);
            }
            if (!removed || kept.isEmpty()) return tabs;
            return kept;
        } catch (Throwable ignored) {
            return tabs;
        }
    }

    /** Redirects any default tab or tab switch targeting Reels (CLIPS) to Home (FEED). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Object tab(Object tab) {
        try {
            if (!(tab instanceof Enum<?>)) return tab;
            Enum<?> value = (Enum<?>) tab;
            if (!REELS_TAB.equals(value.name())) return tab;
            return Enum.valueOf((Class) value.getDeclaringClass(), HOME_TAB);
        } catch (Throwable ignored) {
            return tab;
        }
    }

    /** Drops Reels carousels, suggested posts/accounts, Threads, surveys, and shopping from Home feed. */
    public static Object filterFeedItem(Object item) {
        if (item == null) return null;
        try {
            for (Field field : enumFieldsOf(item.getClass())) {
                Object value = field.get(item);
                if (value instanceof Enum<?> && SLOP_FEED_UNITS.contains(((Enum<?>) value).name())) {
                    return null;
                }
            }
            return item;
        } catch (Throwable ignored) {
            return item;
        }
    }

    private static List<Field> enumFieldsOf(Class<?> owner) {
        List<Field> cached = ENUM_FIELDS.get(owner);
        if (cached != null) return cached;
        List<Field> found = new ArrayList<>();
        for (Field field : owner.getDeclaredFields()) {
            if (Modifier.isStatic(field.getModifiers()) || !Enum.class.isAssignableFrom(field.getType())) continue;
            field.setAccessible(true);
            found.add(field);
        }
        List<Field> immutable = Collections.unmodifiableList(found);
        ENUM_FIELDS.put(owner, immutable);
        return immutable;
    }

    /** Empties the algorithmic Explore grid page while leaving Search working. */
    public static boolean hideExploreGrid(List<?> sections) {
        return true;
    }

    /** Records the load-more row state owned by the Explore fragment. */
    public static void trackExploreState(Object state) {
        if (state != null) {
            EXPLORE_STATES.put(state, Boolean.TRUE);
        }
    }

    /** Hides the "+" load-more row on the emptied Explore grid only. */
    public static int hideExploreLoadMore(Object state, int show) {
        if (show == 0 || state == null || !EXPLORE_STATES.containsKey(state)) return show;
        return 0;
    }

    /** Defaults Home's saved feed selection to Following when unset or set to For You. */
    public static String defaultFollowingFeed(String saved) {
        try {
            if (saved == null || saved.isEmpty() || FOR_YOU_FEED.equals(saved) || "FOR_YOU".equals(saved)) {
                return FOLLOWING_FEED;
            }
            return saved;
        } catch (Throwable ignored) {
            return saved;
        }
    }

    /** Removes For You options from Home's feed picker list in place so Following stays selected. */
    public static void limitFeedPicker(List<?> items) {
        if (items == null || items.size() <= 1) return;
        try {
            List<Object> drop = new ArrayList<>();
            for (Object item : items) {
                if (item == null) continue;
                String label = item.toString();
                if (label.contains(FOR_YOU_FEED) || "FOR_YOU".equals(label)) {
                    drop.add(item);
                }
            }
            if (!drop.isEmpty() && drop.size() < items.size()) {
                items.removeAll(drop);
            }
        } catch (Throwable ignored) {
            // Fail open: keep Instagram's original picker list.
        }
    }

    /** Returns true when a caption or text contains a blocked adult/slop term as a whole word. */
    public static boolean isBlockedText(String text) {
        if (text == null || text.isEmpty()) return false;
        try {
            return BLOCKED_WORDS_PATTERN.matcher(text).find();
        } catch (Throwable ignored) {
            return false;
        }
    }
}
