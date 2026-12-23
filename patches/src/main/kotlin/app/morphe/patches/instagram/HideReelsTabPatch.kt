/*
 * Copyright 2026 HushGram contributors
 * https://github.com/SysAdminDoc/HushGram (GPL-3.0, commit b7498a4, v0.0.26).
 * Modified for Flyboy Patches: standalone patch hiding the Reels tab at patch time (no settings UI).
 */
package app.morphe.patches.instagram

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.BuilderInstruction
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

private const val REELS = "CLIPS"
private const val HOME = "FEED"
private const val REELS_MODULE = "clips_viewer_clips_tab"
private const val TAB_HOST_STATE = "MainTabControllerImpl.BUNDLE_KEY_IS_CURRENT_TAB_LOADED"
private const val TAB_SWITCH_REPORT = "feed_viewpager_view_not_found"
private const val LIST = "Ljava/util/List;"
private const val SESSION = "Lcom/instagram/common/session/UserSession;"
private const val SHOWN_TABS =
    "Lapp/morphe/extension/instagram/ProductivityFilter;->tabs(Ljava/util/List;)Ljava/util/List;"
private const val TAB_TO_OPEN =
    "Lapp/morphe/extension/instagram/ProductivityFilter;->tab(Ljava/lang/Object;)Ljava/lang/Object;"

private fun Method.paramRegAt(index: Int): Int {
    val impl = implementation ?: return 0
    val params = parameterTypes.map(CharSequence::toString)
    val total = params.sumOf { if (it == "J" || it == "D") 2 else 1 } +
        (if ((accessFlags and 0x8) != 0) 0 else 1)
    val base = impl.registerCount - total + (if ((accessFlags and 0x8) != 0) 0 else 1)
    return base + params.take(index).sumOf { if (it == "J" || it == "D") 2 else 1 }
}

private fun Method.sameSignature(other: MethodReference): Boolean =
    name == other.name && returnType == other.returnType &&
        parameterTypes.map(CharSequence::toString) == other.parameterTypes.map(CharSequence::toString)

@Suppress("unused")
val hideInstagramReelsTabPatch = bytecodePatch(
    name = "Hide the Reels tab",
    description = "Removes the Reels tab from Instagram's bottom bar and redirects Reels tab opens " +
        "to Home. Experimental and untested on device.",
    default = false,
) {
    extendWith("extensions/instagram.mpe")
    compatibleWith(InstagramCompatibility.INSTAGRAM)

    execute {
        val enums = mutableListOf<ClassDef>()
        val hosts = mutableListOf<Method>()
        classDefForEach { classDef ->
            classDef.methods.forEach { method ->
                if (method.name != "<clinit>" && method.name != "<init>") return@forEach
                val strings = method.allInstructions().mapNotNull { it.stringLiteral() }
                if (method.name == "<clinit>" && classDef.superclass == "Ljava/lang/Enum;" &&
                    REELS in strings && REELS_MODULE in strings
                ) {
                    enums += classDef
                }
                if (method.name == "<init>" && TAB_HOST_STATE in strings) {
                    hosts += method
                }
            }
        }
        val tabs = enums.singleOrNull()
            ?: throw PatchException("Hide the Reels tab: expected 1 tab enum, found ${enums.size}")
        val setup = tabs.methods.single { it.name == "<clinit>" }.allInstructions()
        if (setup.none { it.stringLiteral() == HOME }) {
            throw PatchException("Hide the Reels tab: ${tabs.type} has no $HOME tab")
        }
        val reelsIdx = setup.indices.singleOrNull { setup[it].stringLiteral() == REELS }
            ?: throw PatchException("Hide the Reels tab: expected 1 $REELS literal in ${tabs.type}.<clinit>")
        val reelsField = setup.drop(reelsIdx).firstNotNullOfOrNull { ins ->
            ins.fieldRef()?.takeIf {
                ins.opcode == Opcode.SPUT_OBJECT && it.definingClass == tabs.type && it.type == tabs.type
            }
        } ?: throw PatchException("Hide the Reels tab: ${tabs.type}.<clinit> does not store $REELS")

        val host = hosts.singleOrNull()
            ?: throw PatchException("Hide the Reels tab: expected 1 tab host constructor, found ${hosts.size}")
        val hostCode = host.allInstructions()
        val listCalls = hostCode.indices.mapNotNull { i ->
            val call = hostCode[i].methodRef() ?: return@mapNotNull null
            if (call.returnType != LIST || SESSION !in call.parameterTypes.map(CharSequence::toString)) return@mapNotNull null
            val kept = hostCode.getOrNull(i + 2)
            val stored = hostCode.getOrNull(i + 1)?.opcode == Opcode.MOVE_RESULT_OBJECT &&
                kept?.opcode == Opcode.IPUT_OBJECT &&
                kept.fieldRef()?.let { it.definingClass == host.definingClass && it.type == LIST } == true
            if (stored) call else null
        }
        val call = listCalls.singleOrNull()
            ?: throw PatchException("Hide the Reels tab: expected 1 tab list builder call, found ${listCalls.size}")
        val builderClass = classDefByOrNull(call.definingClass)
            ?: throw PatchException("Hide the Reels tab: missing ${call.definingClass}")
        val builderDef = builderClass.methods.singleOrNull { it.sameSignature(call) }
            ?: throw PatchException("Hide the Reels tab: missing ${call.definingClass}->${call.name}")
        val builderReturn = builderDef.allInstructions().indices.singleOrNull {
            builderDef.allInstructions()[it].opcode == Opcode.RETURN_OBJECT
        } ?: throw PatchException("Hide the Reels tab: expected 1 return-object in tab list builder")

        val homes = builderClass.methods.filter { it.returnType == tabs.type }.flatMap { method ->
            val code = method.allInstructions()
            code.indices.filter { i ->
                val read = code[i]
                val back = code.getOrNull(i + 1)
                read.opcode == Opcode.SGET_OBJECT &&
                    read.fieldRef()?.let {
                        it.definingClass == reelsField.definingClass && it.name == reelsField.name && it.type == reelsField.type
                    } == true &&
                    back?.opcode == Opcode.RETURN_OBJECT &&
                    (back as OneRegisterInstruction).registerA == (read as OneRegisterInstruction).registerA
            }.map { method to it + 1 }
        }
        val (homeDef, homeReturn) = homes.singleOrNull()
            ?: throw PatchException("Hide the Reels tab: expected 1 method returning Reels as home, found ${homes.size}")

        val hostClass = classDefByOrNull(host.definingClass)
            ?: throw PatchException("Hide the Reels tab: missing ${host.definingClass}")
        val switchDef = hostClass.methods.singleOrNull { m ->
            m.allInstructions().any { it.stringLiteral() == TAB_SWITCH_REPORT }
        } ?: throw PatchException("Hide the Reels tab: expected 1 tab switch method")
        val tabParamIdx = switchDef.parameterTypes.indices.singleOrNull {
            switchDef.parameterTypes[it].toString() == tabs.type
        } ?: throw PatchException("Hide the Reels tab: expected 1 tab parameter in tab switch")
        val switchTabReg = switchDef.paramRegAt(tabParamIdx)
        if (switchTabReg > 255) {
            throw PatchException("Hide the Reels tab: tab switch parameter v$switchTabReg exceeds v255")
        }

        val builder = mutableClassDefBy(builderDef.definingClass).methods.single { it.sameSignature(builderDef) }
        val home = mutableClassDefBy(homeDef.definingClass).methods.single { it.sameSignature(homeDef) }
        val switch = mutableClassDefBy(switchDef.definingClass).methods.single { it.sameSignature(switchDef) }
        if ((home.implementation!!.instructions[homeReturn] as BuilderInstruction).location.labels.isNotEmpty()) {
            throw PatchException("Hide the Reels tab: jump targets Reels return in ${home.definingClass}->${home.name}")
        }
        if ((switch.implementation!!.instructions[0] as BuilderInstruction).location.labels.isNotEmpty()) {
            throw PatchException("Hide the Reels tab: jump targets start of tab switch")
        }

        val builderRetReg = (builder.implementation!!.instructions[builderReturn] as OneRegisterInstruction).registerA
        builder.replaceInstruction(builderReturn, "invoke-static/range { v$builderRetReg .. v$builderRetReg }, $SHOWN_TABS")
        builder.addInstructions(
            builderReturn + 1,
            """
                move-result-object v$builderRetReg
                return-object v$builderRetReg
            """,
        )

        val homeRetReg = (home.implementation!!.instructions[homeReturn] as OneRegisterInstruction).registerA
        home.addInstructions(
            homeReturn,
            """
                invoke-static/range { v$homeRetReg .. v$homeRetReg }, $TAB_TO_OPEN
                move-result-object v$homeRetReg
                check-cast v$homeRetReg, ${tabs.type}
            """,
        )

        switch.addInstructions(
            0,
            """
                invoke-static/range { v$switchTabReg .. v$switchTabReg }, $TAB_TO_OPEN
                move-result-object v$switchTabReg
                check-cast v$switchTabReg, ${tabs.type}
            """,
        )
    }
}
