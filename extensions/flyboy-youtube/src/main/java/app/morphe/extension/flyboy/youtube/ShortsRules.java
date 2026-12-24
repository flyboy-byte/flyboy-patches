/*
 * Flyboy Patches - pure Java YouTube Shorts detection rules (zero android.* imports).
 */
package app.morphe.extension.flyboy.youtube;

public final class ShortsRules {
    private static final String[] SHORTS_COMPONENT_TOKENS = {
            "shorts_shelf",
            "inline_shorts",
            "shorts_grid",
            "shorts_video_cell",
            "shorts_pivot_item",
            "shorts_lockup",
            "reel_carousel",
            "reel_watch_follow_up_survey",
            "reel_item_watch",
            "shorts_search_shelf",
    };

    private ShortsRules() {}

    /** True if {@code enumName} identifies a YouTube Shorts bottom-bar tab. */
    public static boolean isShortsTabEnum(String enumName) {
        if (enumName == null) return false;
        return "TAB_SHORTS".equals(enumName)
                || "TAB_SHORTS_CAIRO".equals(enumName)
                || "FEshorts".equals(enumName);
    }

    /** True if a Litho ConversionContext string represents a Shorts shelf, carousel, grid, or cell. */
    public static boolean isShortsComponent(String contextString) {
        if (contextString == null || contextString.isEmpty()) return false;
        for (String token : SHORTS_COMPONENT_TOKENS) {
            if (contextString.contains(token)) return true;
        }
        return false;
    }
}
