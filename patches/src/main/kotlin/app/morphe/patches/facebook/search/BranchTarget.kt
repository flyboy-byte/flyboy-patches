/*
 * Copyright 2026 Hushfacebook contributors
 * https://github.com/SysAdminDoC/Hushfacebook
 *
 * Modified for Flyboy Patches, 2026: only branchTarget, from the original's
 * search/MetaAiSearchAnchors.kt, which holds the Meta AI search hooks.
 */
package app.morphe.patches.facebook.search

import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.OffsetInstruction

/** The index of the instruction the branch at [index] of [code] lands on, or null. */
internal fun branchTarget(code: List<Instruction>, index: Int): Int? {
    val branch = code[index] as? OffsetInstruction ?: return null
    var address = 0
    val addresses = code.map { val at = address; address += it.codeUnits; at }
    return addresses.indexOf(addresses[index] + branch.codeOffset).takeIf { it >= 0 }
}
