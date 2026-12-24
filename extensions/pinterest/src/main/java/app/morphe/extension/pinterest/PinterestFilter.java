/*
 * Copyright 2026 browzomje
 * https://github.com/browzomje/browzomje-patches (GPL-3.0, commit 1f8e480).
 * Modified for Flyboy Patches: standalone ad-view hiding and offline link cleaning.
 */
package app.morphe.extension.pinterest;

import android.content.ClipData;
import android.content.Intent;
import android.view.View;
import android.view.ViewGroup;

/** Patch-time helpers for Pinterest (no settings UI bloat; every method fails open). */
@SuppressWarnings("unused")
public final class PinterestFilter {
    private PinterestFilter() {}

    /** Collapses an ad-only view to GONE so it takes no space. */
    public static void hideAdView(View view) {
        if (view == null) return;
        try {
            view.setVisibility(View.GONE);
            ViewGroup.LayoutParams lp = view.getLayoutParams();
            if (lp != null) {
                lp.width = 0;
                lp.height = 0;
                view.setLayoutParams(lp);
            }
        } catch (Throwable ignored) {
            // Fail open: keep original view.
        }
    }

    /** Cleans tracking params from Intent.EXTRA_TEXT; leaves every other extra untouched. */
    public static String sanitizeExtra(String key, String value) {
        if (value == null || !Intent.EXTRA_TEXT.equals(key)) return value;
        return UrlStripper.cleanText(value);
    }

    /** Cleans tracking params from copied Pinterest URLs; returns same ClipData if unchanged. */
    public static ClipData sanitizeClipData(ClipData clip) {
        if (clip == null || clip.getItemCount() == 0) return clip;
        try {
            ClipData.Item item = clip.getItemAt(0);
            CharSequence text = item == null ? null : item.getText();
            if (text == null) return clip;
            String raw = text.toString();
            String cleaned = UrlStripper.cleanText(raw);
            if (cleaned.equals(raw)) return clip;
            return ClipData.newPlainText(clip.getDescription().getLabel(), cleaned);
        } catch (Throwable ignored) {
            return clip;
        }
    }
}
