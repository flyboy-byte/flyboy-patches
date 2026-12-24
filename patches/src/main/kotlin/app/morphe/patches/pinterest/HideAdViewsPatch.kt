/*
 * Copyright 2026 browzomje
 * https://github.com/browzomje/browzomje-patches (GPL-3.0, commit 1f8e480).
 * Modified for Flyboy Patches: standalone always-on-when-selected ad view hiding, default off.
 */
package app.morphe.patches.pinterest

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode

private const val PINTEREST_FILTER = "Lapp/morphe/extension/pinterest/PinterestFilter;"

private val AD_VIEW_CLASSES = listOf(
    "Lcom/pinterest/featurelibrary/textads/TextAdView;",
    "Lcom/pinterest/activity/pin/view/modules/LegacyPromotedCloseupActionButtonModule;",
    "Lcom/pinterest/feature/pin/closeup/view/PromotedPinCloseupFloatingActionBarModule;",
    "Lcom/pinterest/feature/board/detail/header/view/lego/BoardSponsoredCuratorView;",
)

private fun adViewConstructorFingerprint(className: String) = Fingerprint(
    definingClass = className,
    name = "<init>",
    returnType = "V",
    parameters = listOf("Landroid/content/Context;", "Landroid/util/AttributeSet;", "I"),
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.CONSTRUCTOR),
)

@Suppress("unused")
val hidePinterestAdViewsPatch = bytecodePatch(
    name = "Hide ad views",
    description = "Collapses Pinterest's ad-only feed cards, promoted action bars, and sponsored board headers.",
    default = false,
) {
    compatibleWith(PinterestCompatibility.PINTEREST)
    extendWith("extensions/pinterest.mpe")

    execute {
        val call = "invoke-static/range { p0 .. p0 }, $PINTEREST_FILTER->hideAdView(Landroid/view/View;)V"
        for (className in AD_VIEW_CLASSES) {
            val method = adViewConstructorFingerprint(className).methodOrNull ?: continue
            val returnIndex = method.implementation?.instructions?.indexOfLast { it.opcode == Opcode.RETURN_VOID } ?: -1
            if (returnIndex >= 0) method.addInstructions(returnIndex, call)
        }
    }
}
