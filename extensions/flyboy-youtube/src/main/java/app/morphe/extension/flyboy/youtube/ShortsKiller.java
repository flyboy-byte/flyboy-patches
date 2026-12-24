/*
 * Flyboy Patches - standalone YouTube Shorts killer.
 * Lives in app.morphe.extension.flyboy.youtube so it never collides with official Morphe Patches.
 */
package app.morphe.extension.flyboy.youtube;

import android.view.View;

@SuppressWarnings("unused")
public final class ShortsKiller {
    private static volatile String lastNavEnumName;

    private ShortsKiller() {}

    /** Hook: called right after YouTube resolves a bottom-bar navigation tab enum value. */
    public static void onNavigationEnum(Object enumValue) {
        try {
            if (enumValue instanceof Enum<?>) {
                lastNavEnumName = ((Enum<?>) enumValue).name();
            } else if (enumValue != null) {
                lastNavEnumName = enumValue.toString();
            }
        } catch (Throwable ignored) {
            lastNavEnumName = null;
        }
    }

    /** Hook: called right after YouTube creates a bottom-bar tab View. */
    public static void onNavigationTabView(View view) {
        try {
            String name = lastNavEnumName;
            lastNavEnumName = null;
            if (view != null && ShortsRules.isShortsTabEnum(name)) {
                view.setVisibility(View.GONE);
            }
        } catch (Throwable ignored) {
        }
    }

    /** Hook: checks a Litho {@code ConversionContext} before component creation completes. */
    public static boolean isShortsContext(Object conversionContext) {
        if (conversionContext == null) return false;
        try {
            return ShortsRules.isShortsComponent(conversionContext.toString());
        } catch (Throwable ignored) {
            return false;
        }
    }
}
