/*
 * Copyright (C) 2026 piko <https://github.com/crimera/piko> (GPL-3.0, commit 969c49f).
 * Modified for Flyboy Patches: standalone patch hiding "For You" at patch time (productivity mode,
 * same philosophy as YouTube Remove Shorts). No piko-library or settings UI.
 */
package app.morphe.patches.newx

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.string
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.VariableRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.TypeReference

private const val HOME_TABBED_SCOPE = "Lcom/x/home/tabbed/"
private const val OBJECT_ARRAY = "[Ljava/lang/Object;"
private const val OBJECT = "Ljava/lang/Object;"
private const val TOPIC_FILTER_FLAG = "co_timeline_topic_filter_enabled"
private const val HIDE_FOR_YOU =
    "Lapp/morphe/extension/newx/ProductivityFilter;->hideForYouTab(Ljava/lang/Object;)Ljava/lang/Object;"

private val OBJECT_MOVES = setOf(Opcode.MOVE_OBJECT, Opcode.MOVE_OBJECT_FROM16, Opcode.MOVE_OBJECT_16)

private object HomeTabbedComponentFingerprint : Fingerprint(
    definingClass = HOME_TABBED_SCOPE,
    name = "<init>",
    returnType = "V",
    filters = listOf(string(TOPIC_FILTER_FLAG)),
    custom = { method, _ -> method.hasHomeTabRouteCreation() },
)

private fun Instruction.usedRegs(): List<Int> = when (this) {
    is FiveRegisterInstruction -> listOf(registerC, registerD, registerE, registerF, registerG).take(registerCount)
    is RegisterRangeInstruction -> (startRegister until startRegister + registerCount).toList()
    is TwoRegisterInstruction -> listOf(registerA, registerB)
    is OneRegisterInstruction -> listOf(registerA)
    else -> emptyList()
}

private fun List<Instruction>.isHomeTabRouteArray(index: Int): Boolean {
    val ins = getOrNull(index) ?: return false
    if (ins.opcode != Opcode.FILLED_NEW_ARRAY && ins.opcode != Opcode.FILLED_NEW_ARRAY_RANGE) return false
    if ((ins as? VariableRegisterInstruction)?.registerCount != 2) return false
    val type = ((ins as? ReferenceInstruction)?.reference as? TypeReference)?.type ?: return false
    return type.startsWith("[L") && type.endsWith(';')
}

private fun List<Instruction>.receiverAliasesAt(index: Int, receiverReg: Int): Set<Int> {
    val aliases = linkedSetOf(receiverReg)
    for (ins in take(index)) {
        if (ins.opcode !in OBJECT_MOVES) continue
        val move = ins as? TwoRegisterInstruction ?: continue
        if (move.registerB in aliases) aliases += move.registerA else aliases -= move.registerA
    }
    return aliases
}

private fun List<Instruction>.hasSingleHomeTabFieldConsumer(
    startIndex: Int,
    resultReg: Int,
    returnType: String,
    receiverReg: Int,
): Boolean {
    val values = linkedSetOf(resultReg)
    var consumers = 0
    for (index in startIndex until size) {
        val ins = this[index]
        if (ins.opcode in OBJECT_MOVES) {
            val move = ins as? TwoRegisterInstruction ?: return false
            if (move.registerB in values) values += move.registerA else values -= move.registerA
            continue
        }
        if (ins.opcode == Opcode.IPUT_OBJECT) {
            val field = (ins as? ReferenceInstruction)?.reference as? FieldReference ?: return false
            val store = ins as? TwoRegisterInstruction ?: return false
            if (store.registerA in values) {
                if (field.type != returnType || store.registerB !in receiverAliasesAt(index, receiverReg)) return false
                consumers++
                values -= store.registerA
            }
            continue
        }
        if (ins.usedRegs().any { it in values }) return false
    }
    return consumers == 1
}

private fun List<Instruction>.hasHomeTabListFactory(arrayIndex: Int, receiverReg: Int): Boolean {
    val arrayResult = getOrNull(arrayIndex + 1) ?: return false
    if (arrayResult.opcode != Opcode.MOVE_RESULT_OBJECT) return false
    val arrayReg = (arrayResult as? OneRegisterInstruction)?.registerA ?: return false

    val factory = getOrNull(arrayIndex + 2) ?: return false
    if (factory.opcode != Opcode.INVOKE_STATIC && factory.opcode != Opcode.INVOKE_STATIC_RANGE) return false
    val ref = (factory as? ReferenceInstruction)?.reference as? MethodReference ?: return false
    if (ref.parameterTypes.map(CharSequence::toString) != listOf(OBJECT_ARRAY)) return false
    if (factory.usedRegs() != listOf(arrayReg)) return false
    val returnType = ref.returnType
    if (!returnType.startsWith("L") || !returnType.endsWith(';') || returnType == OBJECT) return false
    val resultIns = getOrNull(arrayIndex + 3) ?: return false
    if (resultIns.opcode != Opcode.MOVE_RESULT_OBJECT) return false
    val resultReg = (resultIns as? OneRegisterInstruction)?.registerA ?: return false
    return hasSingleHomeTabFieldConsumer(arrayIndex + 4, resultReg, returnType, receiverReg)
}

private fun Method.hasHomeTabRouteCreation(): Boolean {
    val code = implementation?.instructions?.toList() ?: return false
    val p0 = paramStartRegister()
    return code.indices.any { code.isHomeTabRouteArray(it) && code.hasHomeTabListFactory(it, p0) }
}

@Suppress("unused")
val newXHideForYouTabPatch = bytecodePatch(
    name = "NewX: Hide For You tab",
    description = "Removes the algorithmic For You tab from NewX so Home stays on Following (toggleable in Flyboy X Settings).",
    default = false,
) {
    extendWith("extensions/newx.mpe")
    compatibleWith(NewXCompatibility.NEW_X)
    dependsOn(newXSettingsMenuPatch)

    execute {
        markNewXInstalled("installedForYou")
        val matches = HomeTabbedComponentFingerprint.matchAllOrNull().orEmpty()
        val match = matches.singleOrNull()
            ?: throw PatchException(
                "NewX: Hide For You tab: expected 1 HomeTabbedComponent constructor, found ${matches.size}",
            )
        val method = match.method
        val code = method.instructions.toList()
        val p0 = method.paramStartRegister()
        val arrayIdx = code.indices.singleOrNull { code.isHomeTabRouteArray(it) && code.hasHomeTabListFactory(it, p0) }
            ?: throw PatchException("NewX: Hide For You tab: expected 1 home tab route array")
        val reg = (code[arrayIdx + 1] as OneRegisterInstruction).registerA
        method.addInstructions(
            arrayIdx + 2,
            """
                invoke-static/range { v$reg .. v$reg }, $HIDE_FOR_YOU
                move-result-object v$reg
                check-cast v$reg, $OBJECT_ARRAY
            """,
        )
    }
}
