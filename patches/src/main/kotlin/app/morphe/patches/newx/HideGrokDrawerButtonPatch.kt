/*
 * Copyright (C) 2026 piko <https://github.com/crimera/piko> (GPL-3.0).
 * Modified for Flyboy Patches: standalone patch hiding the Get/Open Grok button in the
 * slide-out profile/navigation drawer without settings UI bloat.
 */
package app.morphe.patches.newx

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.resourcePatch
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction
import org.w3c.dom.Element

private const val DRAWER_SCOPE = "Lcom/x/main/drawer/"
private const val COMPOSER_DESCRIPTOR = "Landroidx/compose/runtime/Composer;"
private val GROK_DRAWER_STRINGS = setOf("drawer_get_grok", "drawer_open_grok")
private val NARROW_CONST_OPCODES = setOf(
    Opcode.CONST,
    Opcode.CONST_4,
    Opcode.CONST_16,
    Opcode.CONST_HIGH16,
)

private var grokDrawerTitleIds: Set<Int> = emptySet()

private val grokDrawerStringIdsPatch = resourcePatch {
    compatibleWith(NewXCompatibility.NEW_X)
    execute {
        document("res/values/public.xml").use { doc ->
            val entries = doc.getElementsByTagName("public")
            grokDrawerTitleIds = (0 until entries.length)
                .map { entries.item(it) as Element }
                .filter {
                    it.getAttribute("type") == "string" &&
                        it.getAttribute("name") in GROK_DRAWER_STRINGS
                }
                .mapNotNull {
                    it.getAttribute("id").removePrefix("0x").toLongOrNull(16)?.toInt()
                }
                .toSet()
        }
        if (grokDrawerTitleIds.isEmpty()) {
            throw PatchException(
                "NewX: Hide Grok button in drawer: neither drawer_get_grok nor drawer_open_grok found in public.xml",
            )
        }
    }
}

private fun Method.loadsAnyNarrowId(ids: Set<Int>): Boolean =
    ids.isNotEmpty() && implementation?.instructions?.any { ins ->
        ins.opcode in NARROW_CONST_OPCODES &&
            (ins as? NarrowLiteralInstruction)?.narrowLiteral?.let { it in ids } == true
    } == true

private object DrawerGrokButtonFingerprint : Fingerprint(
    definingClass = DRAWER_SCOPE,
    returnType = "V",
    custom = { method, _ ->
        method.parameterTypes.any { it.toString() == COMPOSER_DESCRIPTOR } &&
            method.loadsAnyNarrowId(grokDrawerTitleIds)
    },
)

@Suppress("unused")
val newXHideGrokDrawerButtonPatch = bytecodePatch(
    name = "NewX: Hide Grok button in drawer",
    description = "Adds a live toggle in Flyboy X Settings for the Grok button in the slide-out drawer (visible by default).",
    default = false,
) {
    extendWith("extensions/newx.mpe")
    compatibleWith(NewXCompatibility.NEW_X)
    dependsOn(grokDrawerStringIdsPatch, newXSettingsMenuPatch)

    execute {
        val matches = DrawerGrokButtonFingerprint.matchAllOrNull().orEmpty()
            .distinctBy { it.originalMethod.toString() }
        val match = matches.singleOrNull()
            ?: throw PatchException(
                "NewX: Hide Grok button in drawer: expected 1 Grok drawer button composable, found ${matches.size}",
            )
        match.method.prependReturnVoidIf(
            "$NEW_X_SETTINGS->shouldHideGrokDrawer()Z",
            "NewX: Hide Grok button in drawer",
        )
        markNewXInstalled("installedGrokDrawer")
    }
}
