/*
 * Flyboy Patches - modified from Morphe Patches
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.patches.youtube.custom.removeshorts

import app.morphe.patcher.patch.patch
import app.morphe.patches.youtube.layout.hide.shorts.hideShortsComponentsPatch
import app.morphe.patches.youtube.misc.extension.sharedExtensionPatch
import app.morphe.patches.youtube.misc.playservice.versionCheckPatch
import app.morphe.patches.youtube.shared.Constants.COMPATIBILITY_YOUTUBE
import app.morphe.patches.youtube.shared.hookVideoIntent
import app.morphe.patches.youtube.shared.openVideoIntentPatch

private const val EXTENSION_CLASS =
    "Lapp/morphe/extension/youtube/patches/RemoveShortsPatch;"

val removeShortsPatch = patch(
    name = "Remove Shorts",
    description = "Removes Shorts from the app: hides every Shorts surface and stops Shorts from playing.",
) {
    dependsOn(
        sharedExtensionPatch,
        openVideoIntentPatch,
        versionCheckPatch,
        hideShortsComponentsPatch,
    )

    compatibleWith(COMPATIBILITY_YOUTUBE)

    execute {
        // The hook returns true for every Short, which consumes the intent before playback starts.
        hookVideoIntent(EXTENSION_CLASS, detectVideo = false, detectShorts = true)
    }
}
