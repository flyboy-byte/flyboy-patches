/*
 * Copyright 2026 HushGram contributors
 * https://github.com/SysAdminDoc/HushGram (GPL-3.0, commit b7498a4, v0.0.26).
 * Modified for Flyboy Patches: standalone patch forcing the 4 Meta AI search/inbox/home flags
 * off at patch time; no settings UI or extension dependency. Off by default until tested.
 */
package app.morphe.patches.instagram

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch

// Instagram 459.0.0.47.68 MobileConfig flag IDs from HushGram v0.0.26:
// Search tab + results, inbox "Ask Meta AI" bar, inbox Meta AI ring, Home top-bar "hatch" button.
private val META_AI_SEARCH_FLAGS_459 = listOf(
    0x81061000111d2aL,
    0x8103cc00060fb0L,
    0x8103ca001b0fa6L,
    0x8115340001781bL,
)

@Suppress("unused")
val hideInstagramMetaAiPatch = bytecodePatch(
    name = "Hide Meta AI",
    description = "Forces Instagram's Meta AI search, inbox bar/ring, and Home top-bar flags off " +
        "for 459.0.0.47.68. Experimental and untested on device.",
    default = false,
) {
    compatibleWith(InstagramCompatibility.INSTAGRAM)

    execute {
        val reads = findBooleanFlagReads("Hide Meta AI", META_AI_SEARCH_FLAGS_459)
        reads.groupBy { Triple(it.classType, it.methodName, it.parameters) }.forEach { (_, group) ->
            val first = group.first()
            val method = mutableClassDefBy(first.classType).methods.single {
                it.name == first.methodName &&
                    it.returnType == first.returnType &&
                    it.parameterTypes.map(CharSequence::toString) == first.parameters
            }
            // Edit from highest instruction index down so earlier indices stay valid.
            group.sortedByDescending { it.moveResultIndex }.forEach { read ->
                if (read.register > 15) {
                    throw PatchException(
                        "Hide Meta AI: register v${read.register} exceeds const/4 range in ${first.classType}->${first.methodName}",
                    )
                }
                method.addInstructions(
                    read.moveResultIndex + 1,
                    "const/4 v${read.register}, 0x0",
                )
            }
        }
    }
}
