/*
 * Copyright 2026 Piko contributors
 * https://github.com/crimera/piko (GPL-3.0).
 * Modified for Flyboy Patches: standalone patch hiding Grok, Spaces, and Communities nav tabs
 * with no settings UI or piko-library bloat.
 */
package app.morphe.patches.newx

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.fieldAccess
import app.morphe.patcher.methodCall
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.util.getReference
import app.morphe.patcher.util.registersUsed
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.formats.Instruction35c
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

private const val MAP_DESCRIPTOR = "Ljava/util/Map;"
private const val LINKED_HASH_MAP_DESCRIPTOR = "Ljava/util/LinkedHashMap;"
private const val FILTER_NAV_TABS =
    "Lapp/morphe/extension/newx/ProductivityFilter;->filterNavTabs(Ljava/util/Map;)Ljava/util/Map;"

private object NewXTabDataFingerprint : Fingerprint(
    definingClass = "Lcom/x/main/",
    name = "<init>",
    returnType = "V",
    filters = listOf(
        methodCall(
            opcode = Opcode.INVOKE_STATIC,
            name = "getEntries",
            parameters = emptyList(),
            returnType = "Lkotlin/enums/EnumEntries;",
        ),
        fieldAccess(
            opcode = Opcode.SGET_OBJECT,
            name = "COMMUNITIES",
        ),
        fieldAccess(
            opcode = Opcode.SGET_OBJECT,
            name = "SPACES",
        ),
        methodCall(
            opcode = Opcode.INVOKE_INTERFACE,
            definingClass = MAP_DESCRIPTOR,
            name = "put",
            parameters = listOf("Ljava/lang/Object;", "Ljava/lang/Object;"),
            returnType = "Ljava/lang/Object;",
        ),
    ),
)

@Suppress("unused")
val hideGrokAndSlopTabsPatch = bytecodePatch(
    name = "Hide Grok, Spaces, and Communities tabs",
    description = "Adds live toggles in Flyboy X Settings for the Grok (visible by default), Spaces, and Communities nav tabs.",
    default = false,
) {
    extendWith("extensions/newx.mpe")
    compatibleWith(NewXCompatibility.NEW_X)
    dependsOn(newXSettingsMenuPatch)

    execute {
        markNewXInstalled("installedNavTabs")
        val matches = NewXTabDataFingerprint.matchAllOrNull().orEmpty()
        val match = matches.singleOrNull()
            ?: throw PatchException("Hide Grok/slop tabs: expected 1 tab data constructor, found ${matches.size}")
        val method = match.method
        val putIndex = match.instructionMatches.last().index

        val wrapper = method.instructions.withIndex()
            .drop(putIndex + 1)
            .firstOrNull { (_, ins) ->
                if (ins.opcode != Opcode.INVOKE_DIRECT) return@firstOrNull false
                val ref = ins.getReference<MethodReference>() ?: return@firstOrNull false
                ref.name == "<init>" &&
                    ref.parameterTypes.any { it.toString() == LINKED_HASH_MAP_DESCRIPTOR }
            }
            ?: throw PatchException("Hide Grok/slop tabs: could not find tab data wrapper constructor")

        val initCall = wrapper.value as? Instruction35c
            ?: throw PatchException("Hide Grok/slop tabs: wrapper constructor is not a 35c instruction")
        val ref = initCall.getReference<MethodReference>()
            ?: throw PatchException("Hide Grok/slop tabs: wrapper constructor missing reference")
        val mapArgIndex = ref.parameterTypes.indexOfFirst { it.toString() == LINKED_HASH_MAP_DESCRIPTOR }
        val mapReg = initCall.registersUsed[mapArgIndex + 1]
        if (mapReg > 0xff) {
            throw PatchException("Hide Grok/slop tabs: tab map register v$mapReg exceeds 8-bit limit")
        }

        method.addInstructions(
            wrapper.index,
            """
                invoke-static/range { v$mapReg .. v$mapReg }, $FILTER_NAV_TABS
                move-result-object v$mapReg
                check-cast v$mapReg, $LINKED_HASH_MAP_DESCRIPTOR
            """,
        )
    }
}
