/*
 * Copyright 2026 HushGram contributors
 * https://github.com/SysAdminDoc/HushGram (GPL-3.0).
 * Modified for Flyboy Patches: standalone patch that enables Instagram's Following feed picker
 * and defaults Home to Following with no settings UI bloat.
 */
package app.morphe.patches.instagram

import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.util.addInstructionsAtControlFlowLabel
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.WideLiteralInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

private const val PATCH = "Start Home on Following"
private const val SAVED_FEED_KEY = "last_selected_feed_type"
private const val FEED_PICKER = "FeedPickerStateManager"
private const val FREEZE_REACH = 6

// Instagram 459 MobileConfig flag IDs (from HushGram StartOnFollowingPatch.kt).
private const val REMEMBERED_FEED_FLAG = 0x810d5e00064c4aL
private const val FOR_YOU_PICKER_FLAG = 0x810d5e00004c44L
private val FEED_PICKER_FLAGS = listOf(REMEMBERED_FEED_FLAG, FOR_YOU_PICKER_FLAG)

private const val DEFAULT_FOLLOWING =
    "Lapp/morphe/extension/instagram/ProductivityFilter;->defaultFollowingFeed(Ljava/lang/String;)Ljava/lang/String;"
private const val LIMIT_PICKER =
    "Lapp/morphe/extension/instagram/ProductivityFilter;->limitFeedPicker(Ljava/util/List;)V"

@Suppress("unused")
val startInstagramOnFollowingPatch = bytecodePatch(
    name = "Start Home on Following",
    description = "Defaults Instagram's Home feed to Following instead of algorithmic For You " +
        "and removes For You from the feed picker. Experimental and untested on device.",
    default = false,
) {
    extendWith("extensions/instagram.mpe")
    compatibleWith(InstagramCompatibility.INSTAGRAM)

    execute {
        val reads = findBooleanFlagReads(PATCH, FEED_PICKER_FLAGS)

        // 1. Find the class holding last_selected_feed_type and its saved-feed String getter.
        var savedType: String? = null
        var savedMethodName: String? = null
        var savedReturnAt = -1
        var savedReg = -1
        classDefForEach { classDef ->
            val hasInitKey = classDef.methods.any { m ->
                m.name == "<init>" && m.allInstructions().any { it.stringLiteral() == SAVED_FEED_KEY }
            }
            if (!hasInitKey) return@classDefForEach
            val getters = classDef.methods.filter { m ->
                !AccessFlags.STATIC.isSet(m.accessFlags) &&
                    m.name != "<init>" &&
                    m.parameterTypes.isEmpty() &&
                    m.returnType == "Ljava/lang/String;"
            }
            val getter = getters.singleOrNull()
                ?: throw PatchException("$PATCH: ${classDef.type} has ${getters.size} saved-feed getters")
            val code = getter.allInstructions()
            if (code.none { it.opcode == Opcode.CONST_WIDE && (it as WideLiteralInstruction).wideLiteral == REMEMBERED_FEED_FLAG }) {
                throw PatchException("$PATCH: ${classDef.type}->${getter.name} does not read remembered feed flag")
            }
            val returns = code.indices.filter { at ->
                val prev = code.getOrNull(at - 1)
                code[at].opcode == Opcode.RETURN_OBJECT &&
                    prev?.opcode == Opcode.CHECK_CAST &&
                    (prev as ReferenceInstruction).reference.toString() == "Ljava/lang/String;" &&
                    (prev as OneRegisterInstruction).registerA == (code[at] as OneRegisterInstruction).registerA
            }
            val ret = returns.singleOrNull()
                ?: throw PatchException("$PATCH: ${classDef.type}->${getter.name} has ${returns.size} String returns")
            if (savedType != null) throw PatchException("$PATCH: found multiple classes holding $SAVED_FEED_KEY")
            savedType = classDef.type
            savedMethodName = getter.name
            savedReturnAt = ret
            savedReg = (code[ret] as OneRegisterInstruction).registerA
        }
        val holderType = savedType ?: throw PatchException("$PATCH: no class holding $SAVED_FEED_KEY")
        val getterName = savedMethodName!!
        val getterSig = "$holderType->$getterName()Ljava/lang/String;"

        // Hook saved-feed return BEFORE answering flag reads in the same method so indices hold.
        mutableClassDefBy(holderType).methods.single {
            it.name == getterName && it.parameterTypes.isEmpty() && it.returnType == "Ljava/lang/String;"
        }.addInstructionsAtControlFlowLabel(
            savedReturnAt,
            """
                invoke-static/range { v$savedReg .. v$savedReg }, $DEFAULT_FOLLOWING
                move-result-object v$savedReg
            """,
        )

        // 2. Answer both feed-picker flags as true so Following picker & memory are active.
        val readsByMethod = reads.groupBy { Triple(it.classType, it.methodName, it.parameters) }
        readsByMethod.forEach { (key, sites) ->
            val (classType, methodName, params) = key
            val method = mutableClassDefBy(classType).methods.single {
                it.name == methodName && it.parameterTypes.map(CharSequence::toString) == params
            }
            // Shift saved-feed method indices only if the flag read comes after the hooked return.
            val inSavedMethod = classType == holderType && methodName == getterName && params.isEmpty()
            sites.sortedByDescending { it.moveResultIndex }.forEach { site ->
                val shift = if (inSavedMethod && site.moveResultIndex >= savedReturnAt) 2 else 0
                method.replaceInstruction(
                    site.moveResultIndex + shift,
                    "const/4 v${site.register}, 0x1",
                )
            }
        }

        // 3. Remove For You from FeedPickerStateManager's list right before it freezes the list.
        var pickerType: String? = null
        var pickerName: String? = null
        var pickerParams: List<String>? = null
        var freezeAt = -1
        var listReg = -1
        classDefForEach { classDef ->
            classDef.methods.forEach { method ->
                val code = method.allInstructions()
                val loadsPicker = loadsStringOrPooled(method, FEED_PICKER)
                if (!loadsPicker) return@forEach
                val readIdx = code.indices.filter { at ->
                    val called = code[at].methodRef()
                    called != null &&
                        "${called.definingClass}->${called.name}(${called.parameterTypes.joinToString("")})${called.returnType}" == getterSig
                }
                if (readIdx.size != 1) return@forEach
                val read = readIdx.single()
                val freezes = (maxOf(0, read - FREEZE_REACH) until read).filter { at ->
                    val ins = code[at]
                    val called = ins.methodRef()
                    ins.opcode == Opcode.INVOKE_STATIC &&
                        called != null &&
                        called.parameterTypes.map(CharSequence::toString) == listOf("Ljava/util/List;") &&
                        called.returnType != "V"
                }
                if (freezes.size != 1) return@forEach
                if (pickerType != null) throw PatchException("$PATCH: found multiple FeedPickerStateManager freeze sites")
                val freeze = freezes.single()
                pickerType = classDef.type
                pickerName = method.name
                pickerParams = method.parameterTypes.map(CharSequence::toString)
                freezeAt = freeze
                listReg = (code[freeze] as FiveRegisterInstruction).registerC
            }
        }
        val targetPickerType = pickerType
        if (targetPickerType != null) {
            mutableClassDefBy(targetPickerType).methods.single {
                it.name == pickerName && it.parameterTypes.map(CharSequence::toString) == pickerParams
            }.addInstructionsAtControlFlowLabel(
                freezeAt,
                "invoke-static/range { v$listReg .. v$listReg }, $LIMIT_PICKER",
            )
        }
    }
}
