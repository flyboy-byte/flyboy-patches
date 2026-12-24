/*
 * Copyright 2026 josselinonduty
 * https://github.com/josselinonduty/morphe-patches (GPL-3.0).
 * Modified for Flyboy Patches: standalone patch-time chat row hiding (no runtime settings UI).
 */
package app.morphe.extension.snapchat;

import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import java.lang.reflect.Field;
import java.util.regex.Pattern;

public final class UiChatList {
    private UiChatList() {}

    public static final int MY_AI = 1;
    public static final int TEAM_SNAPCHAT = 2;

    private static volatile int enabled;
    private static boolean warned;

    private static final Pattern MY_AI_ROW =
            Pattern.compile("(?m)(?:feedDisplayName|friendDisplayName):\\s*My AI\\s*$");
    private static final Pattern TEAM_ROW =
            Pattern.compile("(?m)(?:feedDisplayName|friendDisplayName):\\s*Team Snapchat\\s*$");

    public static void enable(int mask) {
        enabled |= mask;
    }

    /** Called on every row bind. Rows are recycled, so a shown row is restored too. */
    public static void bind(Object binder, Object model) {
        if (binder == null || model == null) return;
        View row = container(binder);
        if (row != null) setHidden(row, isHidden(model.toString()));
    }

    static boolean isHidden(String model) {
        if (!warned && !model.contains("feedDisplayName: ")) {
            warned = true;
            Log.w("FlyboySnap", "chat row model has no display name, rows are not hidden");
        }
        return matches(MY_AI, MY_AI_ROW, model)
                || matches(TEAM_SNAPCHAT, TEAM_ROW, model);
    }

    private static boolean matches(int row, Pattern name, String model) {
        return (enabled & row) != 0 && name.matcher(model).find();
    }

    private static View container(Object binder) {
        for (Field field : binder.getClass().getDeclaredFields()) {
            if (field.getType() != FrameLayout.class) continue;
            try {
                field.setAccessible(true);
                return (View) field.get(binder);
            } catch (ReflectiveOperationException e) {
                return null;
            }
        }
        return null;
    }

    private static void setHidden(View row, boolean hidden) {
        ViewGroup.LayoutParams lp = row.getLayoutParams();
        if (lp != null) {
            int height = hidden ? 0 : ViewGroup.LayoutParams.WRAP_CONTENT;
            if (lp.height != height) {
                lp.height = height;
                row.setLayoutParams(lp);
            }
        }
        row.setVisibility(hidden ? View.GONE : View.VISIBLE);
    }
}
