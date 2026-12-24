/*
 * Copyright 2026 browzomje
 * https://github.com/browzomje/browzomje-patches (GPL-3.0, commit 1f8e480).
 * Modified for Flyboy Patches: offline tracking-param stripping only (no network calls), default off.
 */
package app.morphe.patches.pinterest

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.methodCall
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

private const val PINTEREST_FILTER = "Lapp/morphe/extension/pinterest/PinterestFilter;"

private object PutExtraStringCallFingerprint : Fingerprint(
    strings = listOf("android.intent.extra.TEXT"),
    filters = listOf(
        methodCall(
            definingClass = "Landroid/content/Intent;",
            name = "putExtra",
            parameters = listOf("Ljava/lang/String;", "Ljava/lang/String;"),
            returnType = "Landroid/content/Intent;",
        ),
    ),
)

private object SetPrimaryClipCallFingerprint : Fingerprint(
    filters = listOf(
        methodCall(
            definingClass = "Landroid/content/ClipboardManager;",
            name = "setPrimaryClip",
            parameters = listOf("Landroid/content/ClipData;"),
            returnType = "V",
        ),
    ),
)

private fun Instruction.argRegs(): List<Int>? = when (this) {
    is FiveRegisterInstruction -> listOf(registerC, registerD, registerE, registerF, registerG).take(registerCount)
    is RegisterRangeInstruction -> (startRegister until startRegister + registerCount).toList()
    else -> null
}

private fun MutableMethod.hookExact(
    owner: String,
    name: String,
    params: List<String>,
    returnType: String,
    inject: (List<Int>) -> String?,
) {
    val code = implementation?.instructions?.toList() ?: return
    code.mapIndexedNotNull { idx, ins ->
        if (ins.opcode != Opcode.INVOKE_VIRTUAL && ins.opcode != Opcode.INVOKE_VIRTUAL_RANGE) return@mapIndexedNotNull null
        val ref = (ins as? ReferenceInstruction)?.reference as? MethodReference ?: return@mapIndexedNotNull null
        if (ref.definingClass != owner || ref.name != name || ref.returnType != returnType) return@mapIndexedNotNull null
        if (ref.parameterTypes.map { it.toString() } != params) return@mapIndexedNotNull null
        val regs = ins.argRegs() ?: return@mapIndexedNotNull null
        idx to regs
    }.reversed().forEach { (idx, regs) ->
        inject(regs)?.let { addInstructions(idx, it) }
    }
}

@Suppress("unused")
val sanitizePinterestLinksPatch = bytecodePatch(
    name = "Sanitize shared and copied links",
    description = "Strips UTM, click-ID, and Pinterest tracking parameters from shared and copied URLs offline.",
    default = false,
) {
    compatibleWith(PinterestCompatibility.PINTEREST)
    extendWith("extensions/pinterest.mpe")

    execute {
        PutExtraStringCallFingerprint.matchAllOrNull().orEmpty().forEach { match ->
            match.method.hookExact(
                "Landroid/content/Intent;",
                "putExtra",
                listOf("Ljava/lang/String;", "Ljava/lang/String;"),
                "Landroid/content/Intent;",
            ) { regs ->
                if (regs.size < 3 || regs[1] > 15 || regs[2] > 15) return@hookExact null
                """
                    invoke-static { v${regs[1]}, v${regs[2]} }, $PINTEREST_FILTER->sanitizeExtra(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;
                    move-result-object v${regs[2]}
                """
            }
        }
        SetPrimaryClipCallFingerprint.matchAllOrNull().orEmpty().forEach { match ->
            match.method.hookExact(
                "Landroid/content/ClipboardManager;",
                "setPrimaryClip",
                listOf("Landroid/content/ClipData;"),
                "V",
            ) { regs ->
                if (regs.size < 2) return@hookExact null
                """
                    invoke-static/range { v${regs[1]} .. v${regs[1]} }, $PINTEREST_FILTER->sanitizeClipData(Landroid/content/ClipData;)Landroid/content/ClipData;
                    move-result-object v${regs[1]}
                """
            }
        }
    }
}
