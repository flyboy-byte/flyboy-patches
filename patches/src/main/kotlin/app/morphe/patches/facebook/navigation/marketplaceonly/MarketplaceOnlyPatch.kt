/*
 * Flyboy Patches
 * https://github.com/flyboy-byte/flyboy-patches
 *
 * Built on Hushfacebook's Marketplace only patch
 * (https://github.com/SysAdminDoc/Hushfacebook, GPL-3.0, Copyright 2026 Hushfacebook contributors).
 * The hooks it depends on (the tab bar filter and the start tab) are ported from there with their
 * own headers; see docs/FACEBOOK_PROVENANCE.md for the upstream commit each file came from.
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */
package app.morphe.patches.facebook.navigation.marketplaceonly

import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patches.facebook.ads.prefetch.blockAdPrefetchPatch
import app.morphe.patches.facebook.ads.telemetry.blockAdTelemetryPatch
import app.morphe.patches.facebook.misc.resignedtrust.fbnsSignersPatch
import app.morphe.patches.facebook.notifications.blockPromotionalNotificationsPatch
import app.morphe.patches.facebook.settings.flyboySettingsPatch
import app.morphe.patches.facebook.misc.resignedtrust.restoreTrustPatch
import app.morphe.patches.facebook.ads.sponsoredmarketplace.hideSponsoredMarketplaceListingsPatch
import app.morphe.patches.facebook.chats.hideReadReceiptsPatch
import app.morphe.patches.facebook.chats.hideTypingIndicatorPatch
import app.morphe.patches.facebook.updates.stopUpdatePromptsPatch
import app.morphe.patches.facebook.navigation.starttab.openOnChosenTabPatch
import app.morphe.patches.facebook.navigation.tabbar.tabBarFilterPatch
import app.morphe.patches.shared.compat.AppCompatibilities

/**
 * Leaves Marketplace, Notifications and the profile or Menu tab in Facebook's tab bar and opens
 * Facebook on Marketplace. Always on: unlike Hushfacebook's version there is no switch, because
 * this bundle exists to make Facebook a Marketplace app.
 */
@Suppress("unused")
val marketplaceOnlyPatch = bytecodePatch(
    name = "Marketplace only",
    description = "Turns Facebook into a Marketplace app. The tab bar keeps only Marketplace, " +
        "Notifications and your profile or Menu, and Facebook opens on Marketplace. Long-press the " +
        "title at the top of any screen for settings: Marketplace ads, a title word list, quiet " +
        "notifications, chat privacy and update prompts, each with its own switch.",
    default = true,
) {
    // The two re-signed fixes keep login, profiles and push working on a build Meta didn't sign.
    dependsOn(tabBarFilterPatch, openOnChosenTabPatch, restoreTrustPatch, fbnsSignersPatch)
    // Ad tracking and background ad downloads stop whether or not an ad ever reaches the screen.
    dependsOn(blockAdPrefetchPatch, blockAdTelemetryPatch)
    // The settings dialog (long-press the icon) and the push filter it switches.
    dependsOn(flyboySettingsPatch, blockPromotionalNotificationsPatch)
    // Marketplace ads, the title word list and the optional chat and update switches. Each one skips
    // itself, with a warning, on a build that lacks its anchors.
    dependsOn(
        hideSponsoredMarketplaceListingsPatch,
        stopUpdatePromptsPatch,
        hideTypingIndicatorPatch,
        hideReadReceiptsPatch,
    )
    compatibleWith(*AppCompatibilities.facebook())
}
