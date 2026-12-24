/*
 * Copyright (C) 2026 piko <https://github.com/crimera/piko> (GPL-3.0).
 * Modified for Flyboy Patches: standalone patch-time toggle with no settings UI.
 */
package app.morphe.patches.newx

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.string

private object NewXNewPostsPillFingerprint : Fingerprint(
    definingClass = "Lcom/x/urt/instructions/",
    returnType = "V",
    filters = listOf(string("ntp")),
    custom = { method, _ ->
        val params = method.parameterTypes.map(CharSequence::toString)
        params.lastOrNull() == "I" &&
            "Lkotlin/jvm/functions/Function0;" in params &&
            "Landroidx/compose/runtime/Composer;" in params
    },
)

@Suppress("unused")
val newXHideNewPostsPillPatch = bytecodePatch(
    name = "NewX: Hide new posts pill",
    description = "Hides the floating new posts pill in NewX timelines (toggleable in Flyboy X Settings).",
    default = false,
) {
    extendWith("extensions/newx.mpe")
    compatibleWith(NewXCompatibility.NEW_X)
    dependsOn(newXSettingsMenuPatch)

    execute {
        val matches = NewXNewPostsPillFingerprint.matchAllOrNull().orEmpty()
            .distinctBy { it.originalMethod.toString() }
        val match = matches.singleOrNull()
            ?: throw PatchException(
                "NewX: Hide new posts pill: expected 1 new-post pill renderer, found ${matches.size}",
            )
        match.method.prependReturnVoidIf(
            "$NEW_X_SETTINGS->shouldHideNewPostsPill()Z",
            "NewX: Hide new posts pill",
        )
        markNewXInstalled("installedNewPostsPill")
    }
}
