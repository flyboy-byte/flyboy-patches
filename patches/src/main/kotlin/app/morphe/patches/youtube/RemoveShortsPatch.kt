/*
 * Flyboy Patches - standalone YouTube Remove Shorts patch.
 * Designed to stack cleanly alongside official Morphe Patches:
 * - Zero extension classes (no app.morphe.extension.youtube.* collision).
 * - Zero MORPHE_BRANDING.TXT or settings dependency.
 * - Hooks YouTube's native Shorts playback intent directly with return-void.
 */
package app.morphe.patches.youtube

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.string
import com.android.tools.smali.dexlib2.AccessFlags

private object ShortsPlaybackIntentFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PROTECTED, AccessFlags.FINAL),
    returnType = "V",
    parameters = listOf("L", "Ljava/util/Map;", "J", "Ljava/lang/String;"),
    filters = listOf(
        string("PLAYBACK_START_DESCRIPTOR_MUTATOR"),
        string("com.google.android.apps.youtube.app.endpoint.flags"),
        string("com.google.android.libraries.youtube.rendering.elements.sender_view"),
    ),
)

private object ShortsPlaybackIntentLegacyFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PROTECTED, AccessFlags.FINAL),
    returnType = "V",
    parameters = listOf("L", "Ljava/util/Map;", "J", "Ljava/lang/String;"),
    filters = listOf(
        string("com.google.android.apps.youtube.app.endpoint.flags"),
        string("ReelWatchFragmentArgs"),
        string("reels_fragment_descriptor"),
    ),
)

@Suppress("unused")
val removeShortsPatch = bytecodePatch(
    name = "Remove Shorts",
    description = "Blocks every YouTube Short from opening or playing (home, subs, search, links). Stacks cleanly with official Morphe Patches.",
    default = false,
) {
    compatibleWith(YouTubeCompatibility.YOUTUBE)

    execute {
        val matches = ShortsPlaybackIntentFingerprint.matchAllOrNull().orEmpty()
            .distinctBy { it.originalMethod.toString() }
            .ifEmpty {
                ShortsPlaybackIntentLegacyFingerprint.matchAllOrNull().orEmpty()
                    .distinctBy { it.originalMethod.toString() }
            }
        val match = matches.singleOrNull()
            ?: throw PatchException(
                "Remove Shorts: expected 1 Shorts playback intent handler, found ${matches.size}",
            )
        // Return immediately before the Shorts player fragment launches.
        // Safe regardless of whether official Morphe Patches also hooks this method.
        match.method.addInstructions(0, "return-void")
    }
}
