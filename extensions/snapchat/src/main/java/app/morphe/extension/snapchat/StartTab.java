/*
 * Copyright 2026 josselinonduty
 * https://github.com/josselinonduty/morphe-patches (GPL-3.0).
 * Modified for Flyboy Patches: hardcoded Chat launch tab (no runtime settings UI).
 */
package app.morphe.extension.snapchat;

import android.util.Log;

import java.lang.reflect.Field;

public final class StartTab {
    private static final String TARGET_TAB = "CHAT";

    private StartTab() {}

    /** Puts CHAT into Snapchat's launch tab result, whose field names are obfuscated. */
    public static void applyChat(Object result) {
        if (result == null) return;
        try {
            for (Field field : result.getClass().getDeclaredFields()) {
                Object[] values = field.getType().getEnumConstants();
                if (values == null) continue;
                for (Object value : values) {
                    if (((Enum<?>) value).name().equals(TARGET_TAB)) {
                        field.setAccessible(true);
                        field.set(result, value);
                        return;
                    }
                }
            }
            Log.w("FlyboySnap", "no launch tab named " + TARGET_TAB);
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w("FlyboySnap", "start on chat not applied", error);
        }
    }
}
