/*
 * Copyright 2026 HushGram contributors
 * https://github.com/SysAdminDoc/HushGram (GPL-3.0, commit b7498a4, v0.0.26).
 * Modified for Flyboy Patches: condensed standalone Redex string-pool and flag-read helpers
 * with no settings-UI or extension dependencies.
 */
package app.morphe.patches.instagram

import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.PatchException
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OffsetInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.instruction.SwitchPayload
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.WideLiteralInstruction
import com.android.tools.smali.dexlib2.iface.instruction.formats.Instruction35c
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference

private val MOVE_WIDES = setOf(Opcode.MOVE_WIDE, Opcode.MOVE_WIDE_FROM16, Opcode.MOVE_WIDE_16)

internal fun Instruction.methodRef(): MethodReference? =
    (this as? ReferenceInstruction)?.reference as? MethodReference

internal fun Instruction.fieldRef(): FieldReference? =
    (this as? ReferenceInstruction)?.reference as? FieldReference

internal fun Instruction.stringLiteral(): String? =
    if (opcode == Opcode.CONST_STRING || opcode == Opcode.CONST_STRING_JUMBO) {
        ((this as ReferenceInstruction).reference as StringReference).string
    } else {
        null
    }

internal fun Method.allInstructions(): List<Instruction> =
    implementation?.instructions?.toList().orEmpty()

internal fun Method.localCount(): Int {
    val impl = implementation ?: return 0
    val params = parameterTypes.sumOf { if (it.toString() == "J" || it.toString() == "D") 2 else 1 } +
        (if ((accessFlags and 0x8) != 0) 0 else 1)
    return maxOf(0, impl.registerCount - params)
}

internal fun BytecodePatchContext.pooledString(pool: MethodReference, number: Int): String? {
    val method = classDefByOrNull(pool.definingClass)?.methods?.singleOrNull {
        it.name == pool.name &&
            it.parameterTypes.map(Any::toString) == listOf("I") &&
            it.returnType == pool.returnType
    } ?: return null
    val code = method.allInstructions()
    val address = IntArray(code.size + 1)
    code.forEachIndexed { idx, ins -> address[idx + 1] = address[idx] + ins.codeUnits }
    code.indices
        .filter { code[it].opcode == Opcode.PACKED_SWITCH || code[it].opcode == Opcode.SPARSE_SWITCH }
        .forEach { sw ->
            val payloadIdx = address.indexOf(address[sw] + (code[sw] as OffsetInstruction).codeOffset)
            val payload = code.getOrNull(payloadIdx) as? SwitchPayload ?: return@forEach
            val case = payload.switchElements.firstOrNull { it.key == number } ?: return@forEach
            val load = code.getOrNull(address.indexOf(address[sw] + case.offset)) ?: return@forEach
            load.stringLiteral()?.let { return it }
        }
    return null
}

private fun poolAsks(code: List<Instruction>): List<Pair<Int, Int>> {
    val calls = code.indices.filter { at ->
        val pool = code[at].methodRef()
        code[at].opcode == Opcode.INVOKE_STATIC &&
            pool != null &&
            pool.returnType == "Ljava/lang/String;" &&
            pool.parameterTypes.map(Any::toString) == listOf("I")
    }
    if (calls.isEmpty()) return emptyList()
    fun number(load: Int, call: Int): Int? {
        val lit = code.getOrNull(load) as? NarrowLiteralInstruction ?: return null
        return lit.narrowLiteral.takeIf {
            (lit as OneRegisterInstruction).registerA == (code[call] as Instruction35c).registerC
        }
    }
    val asks = calls.mapNotNullTo(mutableListOf()) { at -> number(at - 1, at)?.let { at to it } }
    val gotos = code.indices.filter {
        code[it].opcode == Opcode.GOTO || code[it].opcode == Opcode.GOTO_16 || code[it].opcode == Opcode.GOTO_32
    }
    if (gotos.isEmpty()) return asks
    val address = IntArray(code.size + 1)
    code.forEachIndexed { idx, ins -> address[idx + 1] = address[idx] + ins.codeUnits }
    val callAt = calls.associateBy { address[it] }
    for (jump in gotos) {
        val call = callAt[address[jump] + (code[jump] as OffsetInstruction).codeOffset] ?: continue
        number(jump - 1, call)?.let { asks += call to it }
    }
    return asks
}

internal fun BytecodePatchContext.loadsStringOrPooled(method: Method, value: String): Boolean {
    val code = method.allInstructions()
    if (code.any { it.stringLiteral() == value }) return true
    return poolAsks(code).any { (at, number) ->
        pooledString(code[at].methodRef()!!, number) == value
    }
}

private fun Instruction.callArgs(): List<Int> = when (this) {
    is FiveRegisterInstruction -> listOf(registerC, registerD, registerE, registerF, registerG).take(registerCount)
    is RegisterRangeInstruction -> (startRegister until startRegister + registerCount).toList()
    else -> emptyList()
}

internal data class FlagReadSite(
    val flag: Long,
    val classType: String,
    val methodName: String,
    val parameters: List<String>,
    val returnType: String,
    val moveResultIndex: Int,
    val register: Int,
)

/**
 * Finds every `const-wide <flag>` boolean MobileConfig read for each id in [flags].
 * Fails loudly if any flag has zero reads or an unexpected call shape.
 */
internal fun BytecodePatchContext.findBooleanFlagReads(
    patchName: String,
    flags: List<Long>,
): List<FlagReadSite> {
    val flagSet = flags.toSet()
    val reads = mutableListOf<FlagReadSite>()
    classDefForEach { classDef ->
        classDef.methods.forEach { method ->
            val code = method.allInstructions()
            code.forEachIndexed { index, ins ->
                if (ins.opcode != Opcode.CONST_WIDE) return@forEachIndexed
                val flag = (ins as WideLiteralInstruction).wideLiteral
                if (flag !in flagSet) return@forEachIndexed
                val where = "${classDef.type}->${method.name} loads ${flag.toString(16)}"
                var idReg = (ins as OneRegisterInstruction).registerA
                val callAt = (index + 1..minOf(index + 4, code.lastIndex))
                    .firstOrNull { code[it].methodRef() != null }
                    ?: throw PatchException("$patchName: $where with no call after it")
                for (k in index + 1 until callAt) {
                    val mv = code[k] as? TwoRegisterInstruction ?: continue
                    if (code[k].opcode in MOVE_WIDES && mv.registerB == idReg) idReg = mv.registerA
                }
                val call = code[callAt].methodRef()!!
                val args = code[callAt].callArgs()
                if (args.takeLast(2) != listOf(idReg, idReg + 1) ||
                    call.parameterTypes.lastOrNull()?.toString() != "J" ||
                    call.returnType != "Z"
                ) {
                    throw PatchException(
                        "$patchName: $where calls ${call.definingClass}->${call.name} with unexpected signature",
                    )
                }
                val result = code.getOrNull(callAt + 1)
                if (result?.opcode != Opcode.MOVE_RESULT) {
                    throw PatchException("$patchName: $where drops boolean return value")
                }
                reads += FlagReadSite(
                    flag = flag,
                    classType = classDef.type,
                    methodName = method.name,
                    parameters = method.parameterTypes.map(CharSequence::toString),
                    returnType = method.returnType,
                    moveResultIndex = callAt + 1,
                    register = (result as OneRegisterInstruction).registerA,
                )
            }
        }
    }
    val missing = flags.filter { f -> reads.none { it.flag == f } }
    if (missing.isNotEmpty()) {
        throw PatchException(
            "$patchName: missing reads for flag(s): ${missing.joinToString { it.toString(16) }}",
        )
    }
    return reads
}
