/*
 * Copyright (C) 2026 piko <https://github.com/crimera/piko> (GPL-3.0, commit 969c49f).
 * Modified for Flyboy Patches: standalone patch without piko-library or settings UI;
 * off by default until tested on a Pixel 9.
 */
package app.morphe.patches.newx

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.string
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

private const val FLOW_PREFIX = "Lkotlinx/coroutines/flow/"
private const val UNIT_DESCRIPTOR = "Lkotlin/Unit;"
private const val LIST_DESCRIPTOR = "Ljava/util/List;"

private object SpacesBarRefreshFingerprint : Fingerprint(
    returnType = "Ljava/lang/Object;",
    filters = listOf(
        string("DefaultSpacesBarProvider: "),
        string("refresh: isRefresh="),
    ),
)

@Suppress("unused")
val newXHideSpacesBarPatch = bytecodePatch(
    name = "NewX: Hide Spaces bar",
    description = "Clears the Spaces bar above NewX timelines and skips refreshing it (toggleable in Flyboy X Settings).",
    default = false,
) {
    extendWith("extensions/newx.mpe")
    compatibleWith(NewXCompatibility.NEW_X)
    dependsOn(newXSettingsMenuPatch)

    execute {
        markNewXInstalled("installedSpacesBar")
        val matches = SpacesBarRefreshFingerprint.matchAllOrNull().orEmpty()
        val match = matches.singleOrNull()
            ?: throw PatchException(
                "NewX: Hide Spaces bar: expected 1 DefaultSpacesBarProvider.refresh, found ${matches.size}",
            )
        val method = match.method
        val code = method.implementation?.instructions?.toList()
            ?: throw PatchException("NewX: Hide Spaces bar: refresh method has no code")

        data class FlowUpdate(
            val field: FieldReference,
            val setter: MethodReference,
            val isInterface: Boolean,
        )

        val updates = mutableListOf<FlowUpdate>()
        for (i in code.indices) {
            val ins = code[i]
            if (ins.opcode != Opcode.IGET_OBJECT) continue
            val field = (ins as? ReferenceInstruction)?.reference as? FieldReference ?: continue
            if (field.definingClass != method.definingClass || !field.type.startsWith(FLOW_PREFIX)) continue
            val flowReg = (ins as TwoRegisterInstruction).registerA
            for (j in (i + 1) until code.size) {
                val call = code[j]
                val isIface = when (call.opcode) {
                    Opcode.INVOKE_VIRTUAL, Opcode.INVOKE_VIRTUAL_RANGE -> false
                    Opcode.INVOKE_INTERFACE, Opcode.INVOKE_INTERFACE_RANGE -> true
                    else -> continue
                }
                val ref = (call as? ReferenceInstruction)?.reference as? MethodReference ?: continue
                if (ref.returnType != "V" ||
                    ref.parameterTypes.map(Any::toString) != listOf("Ljava/lang/Object;") ||
                    !ref.definingClass.startsWith(FLOW_PREFIX)
                ) continue
                val recv = when (call) {
                    is FiveRegisterInstruction -> call.registerC
                    is RegisterRangeInstruction -> call.startRegister
                    else -> continue
                }
                if (recv == flowReg) {
                    updates += FlowUpdate(field, ref, isIface)
                }
            }
        }
        val update = updates.distinctBy {
            "${it.field.definingClass}->${it.field.name}|${it.setter.definingClass}->${it.setter.name}|${it.isInterface}"
        }.singleOrNull() ?: throw PatchException(
            "NewX: Hide Spaces bar: expected 1 StateFlow update, found ${updates.size}",
        )

        val unitClass = classDefByOrNull(UNIT_DESCRIPTOR)
            ?: throw PatchException("NewX: Hide Spaces bar: missing $UNIT_DESCRIPTOR")
        val unitField = unitClass.fields.singleOrNull {
            (it.accessFlags and 0x8) != 0 && it.type == UNIT_DESCRIPTOR
        } ?: throw PatchException("NewX: Hide Spaces bar: missing Unit.INSTANCE")

        val impl = method.implementation
            ?: throw PatchException("NewX: Hide Spaces bar: missing implementation")
        if (method.paramStartRegister() < 2) {
            throw PatchException("NewX: Hide Spaces bar: need at least 2 local registers")
        }
        val thisReg = method.paramStartRegister()
        val invokeOp = if (update.isInterface) "invoke-interface" else "invoke-virtual"
        method.addInstructions(
            0,
            """
                invoke-static {}, $NEW_X_SETTINGS->shouldHideSpacesBar()Z
                move-result v0
                if-eqz v0, :flyboy_keep_spaces
                move-object/from16 v0, v$thisReg
                iget-object v0, v0, ${update.field.definingClass}->${update.field.name}:${update.field.type}
                invoke-static {}, Ljava/util/Collections;->emptyList()$LIST_DESCRIPTOR
                move-result-object v1
                $invokeOp { v0, v1 }, ${update.setter.definingClass}->${update.setter.name}(Ljava/lang/Object;)V
                sget-object v0, ${unitField.definingClass}->${unitField.name}:${unitField.type}
                return-object v0
                :flyboy_keep_spaces
                nop
            """,
        )
    }
}
