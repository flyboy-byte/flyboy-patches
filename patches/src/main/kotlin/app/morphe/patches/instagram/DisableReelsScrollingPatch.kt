/*
 * Copyright 2026 HushGram contributors
 * https://github.com/SysAdminDoc/HushGram (GPL-3.0, commit b7498a4, v0.0.26).
 * Modified for Flyboy Patches: standalone patch forcing ViewPager2 user input off on the Reels
 * viewer without settings UI or extension dependencies. Off by default until tested.
 */
package app.morphe.patches.instagram

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction

private const val VIEW_PAGER = "Landroidx/viewpager2/widget/ViewPager2;"
private const val SET_USER_INPUT = "setUserInputEnabled"
private const val ANDROID_VIEW = "Landroid/view/View;"
private const val PAGER_VIEW_LOOKUP = "ClipsViewPagerImpl_getViewAtIndex"

@Suppress("unused")
val disableReelsScrollingPatch = bytecodePatch(
    name = "Disable Reels scrolling",
    description = "Turns off swipe-to-next on Instagram's Reels ViewPager2 so you stay on the " +
        "reel you opened. Experimental and untested on device.",
    default = false,
) {
    compatibleWith(InstagramCompatibility.INSTAGRAM)

    execute {
        val lookupMatches = mutableListOf<Method>()
        classDefForEach { classDef ->
            classDef.methods.forEach { method ->
                if (loadsStringOrPooled(method, PAGER_VIEW_LOOKUP)) {
                    lookupMatches += method
                }
            }
        }
        val lookup = lookupMatches.singleOrNull()
            ?: throw PatchException(
                "Disable Reels scrolling: expected 1 method loading $PAGER_VIEW_LOOKUP, found ${lookupMatches.size}",
            )
        val owner = lookup.definingClass
        val pagerField = classDefBy(owner).fields.singleOrNull {
            it.type == VIEW_PAGER && !AccessFlags.STATIC.isSet(it.accessFlags)
        } ?: throw PatchException("Disable Reels scrolling: $owner does not hold exactly one $VIEW_PAGER field")
        val fieldSig = "$owner->${pagerField.name}:$VIEW_PAGER"

        val setups = mutableListOf<Pair<Method, Int>>()
        classDefForEach { classDef ->
            classDef.methods.forEach { method ->
                if (ANDROID_VIEW !in method.parameterTypes.map(CharSequence::toString)) return@forEach
                val code = method.allInstructions()
                val stores = code.indices.filter {
                    code[it].opcode == Opcode.IPUT_OBJECT && code[it].fieldRef()?.toString() == fieldSig
                }
                if (stores.size == 1) {
                    setups += method to stores.single()
                }
            }
        }
        val (setup, storeIdx) = setups.singleOrNull()
            ?: throw PatchException(
                "Disable Reels scrolling: expected 1 setup method storing $fieldSig, found ${setups.size}",
            )
        val code = setup.allInstructions()
        val storeIns = code[storeIdx] as TwoRegisterInstruction
        val pagerReg = storeIns.registerA
        val holderReg = storeIns.registerB
        val freeReg = (0 until minOf(setup.localCount(), 16)).firstOrNull { reg ->
            if (reg == pagerReg || reg == holderReg) return@firstOrNull false
            // Ensure no instruction after the store reads this register before overwriting it.
            val readBeforeWrite = code.drop(storeIdx + 1).any { ins ->
                reg in (0 until 16) && when (ins) {
                    is com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction ->
                        ins.registerA == reg && !ins.opcode.setsRegister()
                    is TwoRegisterInstruction ->
                        ins.registerB == reg || (ins.registerA == reg && !ins.opcode.setsRegister())
                    is com.android.tools.smali.dexlib2.iface.instruction.ThreeRegisterInstruction ->
                        ins.registerB == reg || ins.registerC == reg || (ins.registerA == reg && !ins.opcode.setsRegister())
                    is com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction ->
                        reg in listOf(ins.registerC, ins.registerD, ins.registerE, ins.registerF, ins.registerG).take(ins.registerCount)
                    is com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction ->
                        reg in ins.startRegister until (ins.startRegister + ins.registerCount)
                    else -> false
                }
            }
            !readBeforeWrite
        } ?: throw PatchException(
            "Disable Reels scrolling: ${setup.definingClass}->${setup.name} has no safe free low local register",
        )

        val mutable = mutableClassDefBy(setup.definingClass).methods.single {
            it.name == setup.name &&
                it.returnType == setup.returnType &&
                it.parameterTypes.map(CharSequence::toString) == setup.parameterTypes.map(CharSequence::toString)
        }
        mutable.addInstructions(
            storeIdx + 1,
            """
                const/4 v$freeReg, 0x0
                invoke-virtual { v$pagerReg, v$freeReg }, $VIEW_PAGER->$SET_USER_INPUT(Z)V
            """,
        )
    }
}
