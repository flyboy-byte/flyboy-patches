/*
 * Copyright (C) 2026 piko <https://github.com/crimera/piko> (GPL-3.0, commit 969c49f).
 * Modified for Flyboy Patches: standalone patch without piko-library or settings UI;
 * off by default until tested on a Pixel 9.
 */
package app.morphe.patches.newx

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.fieldAccess
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.Opcode

private const val PAGER_PREFIX = "Landroidx/compose/foundation/pager/"
private const val LAYOUT_PREFIX = "Landroidx/compose/foundation/layout/"
private const val UI_PREFIX = "Landroidx/compose/ui/"
private const val SNAPPING_PREFIX = "Landroidx/compose/foundation/gestures/snapping/"
private const val NESTED_SCROLL_PREFIX = "Landroidx/compose/ui/input/nestedscroll/"
private const val FOUNDATION_PREFIX = "Landroidx/compose/foundation/"

private val VERTICAL_PAGER_PARAMS_17 = listOf(
    PAGER_PREFIX,
    "Landroidx/compose/ui/Modifier;",
    LAYOUT_PREFIX,
    PAGER_PREFIX,
    "I",
    UI_PREFIX,
    SNAPPING_PREFIX,
    "Z",
    "Lkotlin/jvm/functions/Function1;",
    "L",
    SNAPPING_PREFIX,
    FOUNDATION_PREFIX,
    "Lkotlin/jvm/functions/Function4;",
    "Landroidx/compose/runtime/Composer;",
    "I",
    "I",
    "I",
)

private object VerticalPager17Fingerprint : Fingerprint(
    returnType = "V",
    parameters = VERTICAL_PAGER_PARAMS_17,
    filters = listOf(
        fieldAccess(
            opcode = Opcode.SGET_OBJECT,
            definingClass = "Landroidx/compose/foundation/gestures/",
            name = "Vertical",
        ),
    ),
    custom = { method, _ ->
        method.parameterTypes[9].startsWith(NESTED_SCROLL_PREFIX) ||
            method.parameterTypes[9].startsWith(PAGER_PREFIX)
    },
)

@Suppress("unused")
val newXDisableVideoScrollingPatch = bytecodePatch(
    name = "NewX: Disable video player scrolling",
    description = "Turns off vertical swipe-to-next in the NewX video player (toggleable in Flyboy X Settings).",
    default = false,
) {
    extendWith("extensions/newx.mpe")
    compatibleWith(NewXCompatibility.NEW_X)
    dependsOn(newXSettingsMenuPatch)

    execute {
        markNewXInstalled("installedVideoScroll")
        val matches = VerticalPager17Fingerprint.matchAllOrNull().orEmpty()
        val match = matches.singleOrNull()
            ?: throw PatchException(
                "NewX: Disable video player scrolling: expected 1 VerticalPager, found ${matches.size}",
            )
        val method = match.method
        val p0 = method.paramStartRegister()
        val boolIdx = method.parameterTypes.indices.singleOrNull {
            method.parameterTypes[it].toString() == "Z"
        } ?: throw PatchException("NewX: VerticalPager missing unique boolean parameter")
        val userScrollReg = p0 + boolIdx
        val defaultMaskReg = p0 + method.parameterTypes.lastIndex
        val scratchReg = 0
        if (scratchReg == userScrollReg || scratchReg == defaultMaskReg || p0 < 1) {
            throw PatchException("NewX: VerticalPager v0 aliases a parameter register")
        }
        // Clear userScrollEnabled and drop the UserScrollEnabled default bit (0x100) when enabled.
        method.addInstructions(
            0,
            """
                invoke-static {}, $NEW_X_SETTINGS->shouldDisableVideoScroll()Z
                move-result v$scratchReg
                if-eqz v$scratchReg, :flyboy_keep_scroll
                const/16 v$userScrollReg, 0x0
                const/16 v$scratchReg, -0x101
                and-int v$defaultMaskReg, v$defaultMaskReg, v$scratchReg
                :flyboy_keep_scroll
                nop
            """,
        )
    }
}
