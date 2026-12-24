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

    /** Interface added to YouTube's UpbMessage element wrapper so bytes are encoded lazily. */
    public interface ElementBytes {
        byte[] flyboy_getElementBytes();
    }

    /** Hook: checks a Litho {@code ConversionContext} before component creation completes. */
    public static boolean isShortsContext(Object conversionContext) {
        return isShortsElement(conversionContext, null);
    }

    /**
     * Hook: checks a Litho {@code ConversionContext} and, only for generic Search/feed video or
     * shelf-header components, lazily encodes {@code element} to detect Shorts thumbnails/headers.
     */
    public static boolean isShortsElement(Object conversionContext, Object element) {
        if (conversionContext == null) return false;
        try {
            String contextString = conversionContext.toString();
            if (ShortsRules.isShortsComponent(contextString)) return true;
            if (element == null) return false;
            int kind = ShortsRules.candidateBufferKind(contextString);
            if (kind == ShortsRules.BUFFER_NONE) return false;
            byte[] bytes = extractBytes(element);
            return ShortsRules.isShortsBuffer(kind, bytes);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static byte[] extractBytes(Object element) {
        if (element instanceof byte[]) {
            return (byte[]) element;
        }
        if (element instanceof ElementBytes) {
            return ((ElementBytes) element).flyboy_getElementBytes();
        }
        return null;
    }
}
