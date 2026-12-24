/*
 * Copyright 2026 josselinonduty
 * https://github.com/josselinonduty/morphe-patches (GPL-3.0).
 * Modified for Flyboy Patches: standalone patch-time AMOLED dark theme (no settings UI).
 */
package app.morphe.extension.snapchat;

import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.util.TypedValue;

/** Turns the greys of Snapchat's dark theme true OLED black. */
@SuppressWarnings("unused")
public final class Amoled {
    private Amoled() {}

    private static final int SURFACE = 0x121212;
    private static final int RAISED = 0x1E1E1E;

    private static volatile boolean dark;

    /** Hook: Snapchat has just set a theme on its main activity. */
    public static void applyTheme(Context context, Resources.Theme theme) {
        int attr = surfaceAttribute(context);
        if (attr == 0) return;
        TypedValue value = new TypedValue();
        dark = theme.resolveAttribute(attr, value, true)
                && value.data == (0xFF000000 | SURFACE);
        if (!dark) return;
        int overlay = context.getResources()
                .getIdentifier("flyboy_snap_amoled", "style", context.getPackageName());
        if (overlay != 0) theme.applyStyle(overlay, true);
    }

    /** Hook: fill color of a Valdi background. Raised cards step down to former surface grey. */
    public static int fill(int color) {
        if (!dark) return color;
        int alpha = color & 0xFF000000;
        switch (color & 0xFFFFFF) {
            case SURFACE:
                return alpha;
            case RAISED:
                return alpha | SURFACE;
            default:
                return color;
        }
    }

    private static int surfaceAttribute(Context context) {
        try {
            return context.getPackageManager()
                    .getApplicationInfo(context.getPackageName(), PackageManager.GET_META_DATA)
                    .metaData
                    .getInt("app.morphe.flyboy.snapchat.amoled.attribute");
        } catch (PackageManager.NameNotFoundException | NullPointerException error) {
            return 0;
        }
    }
}
