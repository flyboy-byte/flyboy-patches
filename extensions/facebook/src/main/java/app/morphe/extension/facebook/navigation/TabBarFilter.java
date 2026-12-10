/*
 * Copyright 2026 Hushfacebook contributors
 * https://github.com/SysAdminDoc/Hushfacebook
 *
 * Modified for Flyboy Patches, 2026: only the Marketplace only rule is kept; the Reels tab and Hide
 * tabs rules and the tab link answers are removed.
 */
package app.morphe.extension.facebook.navigation;

import androidx.annotation.Nullable;

import java.util.List;
import java.util.Set;

/**
 * The one question Facebook's tab bar list builder asks about each configured tab, right after
 * Facebook's own set of hidden tab ids has answered for it. In this build only Marketplace only
 * answers. Facebook's links to a tab dropped here still switch to it, so the rest of Facebook
 * stays out of reach rather than opening on its own screen.
 */
public final class TabBarFilter {
    private TabBarFilter() {
    }

    /**
     * Injection point in Facebook's tab bar list builder, right after its set of hidden tab ids
     * answered [hidden] for [tab]. Answers whether the tab stays off the bar. Never throws.
     */
    public static boolean hidesTab(boolean hidden, @Nullable Object tab, @Nullable List<?> configured,
                                   @Nullable Set<?> hiddenIds) {
        return MarketplaceOnly.hidesTab(hidden, tab, configured, hiddenIds);
    }
}
