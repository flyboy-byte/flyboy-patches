/*
 * Copyright 2026 Hushfacebook contributors
 * https://github.com/SysAdminDoc/Hushfacebook
 *
 * Modified for Flyboy Patches, 2026: always on, no settings, Marketplace only. The original keeps a
 * switch for each mode and a state for the settings screen; this keeps its tab bar rule unchanged.
 */
package app.morphe.extension.facebook.navigation;

import androidx.annotation.Nullable;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import app.morphe.extension.facebook.shim.DiagnosticCategory;
import app.morphe.extension.facebook.shim.FamilyNames;
import app.morphe.extension.facebook.shim.HookStatus;
import app.morphe.extension.facebook.shim.Logger;

/**
 * What Marketplace only does to Facebook's tab bar: it takes off Home with the news feed, Video,
 * Friends, Feeds, Groups, Gaming and Events, and leaves Marketplace, Notifications, the profile or
 * Menu tab and any tab it doesn't know.
 *
 * <p>Facebook builds the tab bar's list from the tabs its servers configure, leaving out each one
 * whose id is in the set of tabs hidden in its own Settings. The patch calls {@link #hidesTab}
 * right after that set answers for a tab. Facebook builds the list once and keeps it.
 *
 * <p>It fails open: a tab bar that has no Marketplace to keep (not configured for the account, or
 * hidden in Facebook's editor), or a failure in here, leaves the tab bar as Facebook built it.
 */
public final class MarketplaceOnly {
    /** The tabs this takes off the tab bar, by the class Facebook keeps for each. */
    static final Set<String> DROPPED_TABS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            FacebookTabs.HOME_CLASS,
            FacebookTabs.FEEDS_CLASS,
            FacebookTabs.MOST_RECENT_CLASS,
            FacebookTabs.VIDEO_CLASS,
            FacebookTabs.FRIENDS_CLASS,
            FacebookTabs.GROUPS_CLASS,
            FacebookTabs.GAMING_CLASS,
            FacebookTabs.GAMING_CONTROLLER_CLASS,
            FacebookTabs.EVENTS_CLASS)));

    static final String SOURCE = "MarketplaceOnly";
    static final String PREFIX = "Marketplace only: ";

    /** The tab classes a line has been logged for, so a rebuilt tab bar doesn't log them again. */
    private static final Set<String> logged = Collections.synchronizedSet(new HashSet<>());

    private MarketplaceOnly() {
    }

    /** The tab the bar keeps and Facebook opens on. Always Marketplace in this build. */
    @Nullable
    static StartTab keptTab() {
        return StartTab.MARKETPLACE;
    }

    /**
     * Injection point in Facebook's tab bar list builder, right after its set of hidden tab ids
     * answered [hidden] for [tab]. [configured] is the list of tabs the account is configured with
     * and [hiddenIds] the set, each id a String. Answers whether the tab stays off the bar. Never
     * throws.
     */
    public static boolean hidesTab(boolean hidden, @Nullable Object tab, @Nullable List<?> configured,
                                   @Nullable Set<?> hiddenIds) {
        try {
            if (tab == null) return hidden;
            HookStatus.invoked(FamilyNames.MARKETPLACE_ONLY);
            if (hidden) return true;
            String name = tab.getClass().getName();
            if (!DROPPED_TABS.contains(name)) return false;
            if (!hasMarketplace(configured, hiddenIds)) {
                if (logged.add("")) {
                    Logger.diagnosticInfo(DiagnosticCategory.FEED_AND_NAVIGATION, SOURCE,
                            () -> PREFIX + "this tab bar has no Marketplace to open, so it stays as Facebook built it.");
                }
                return false;
            }
            HookStatus.bound(FamilyNames.MARKETPLACE_ONLY, "tab bar");
            if (logged.add(name)) {
                Logger.diagnosticDebug(DiagnosticCategory.FEED_AND_NAVIGATION, SOURCE,
                        () -> PREFIX + "took " + tab.getClass().getSimpleName() + " off the tab bar.");
            }
            return true;
        } catch (Throwable failure) {
            HookStatus.threw(FamilyNames.MARKETPLACE_ONLY, "tab bar", failure);
            return hidden;
        }
    }

    /**
     * Whether the tab bar will have Marketplace: the account is configured with it and it isn't
     * among the tabs hidden in Facebook's own editor. Without it there'd be nothing to open.
     */
    private static boolean hasMarketplace(@Nullable List<?> configured, @Nullable Set<?> hiddenIds) {
        if (configured == null) return false;
        for (Object each : configured) {
            if (each == null || !StartTab.MARKETPLACE.isTab(each.getClass().getName())) continue;
            long id = StartTabRoute.TabBar.tabId(each);
            if (id == -1) return false;
            return hiddenIds == null || !hiddenIds.contains(String.valueOf(id));
        }
        return false;
    }
}
