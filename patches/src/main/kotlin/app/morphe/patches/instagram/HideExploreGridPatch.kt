/*
 * Copyright 2026 HushGram contributors
 * https://github.com/SysAdminDoc/HushGram (GPL-3.0, commit b7498a4, v0.0.26).
 * Modified for Flyboy Patches: standalone patch emptying the Explore grid while keeping Search.
 */
package app.morphe.patches.instagram

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.util.addInstructionsAtControlFlowLabel
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.OffsetInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.TypeReference
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference

private const val HIDE_GRID =
    "Lapp/morphe/extension/instagram/ProductivityFilter;->hideExploreGrid(Ljava/util/List;)Z"
private const val TRACK_STATE =
    "Lapp/morphe/extension/instagram/ProductivityFilter;->trackExploreState(Ljava/lang/Object;)V"
private const val LOAD_MORE_ROW =
    "Lapp/morphe/extension/instagram/ProductivityFilter;->hideExploreLoadMore(Ljava/lang/Object;I)I"
private const val LOAD_MORE_BUTTON = "Lcom/instagram/ui/widget/loadmore/LoadMoreButton;"
private const val EXPLORE_FRAGMENT_TAG = "ExploreFragment.setupAutoplay"
private const val SECTIONS = "sectional_items"
private const val MORE_AVAILABLE = "more_available"
private const val AUTO_LOAD_MORE = "auto_load_more_enabled"
private const val PAGING_TOKEN = "session_paging_token"

private val FIELD_WRITES = setOf(
    Opcode.IPUT, Opcode.IPUT_WIDE, Opcode.IPUT_OBJECT, Opcode.IPUT_BOOLEAN,
    Opcode.IPUT_BYTE, Opcode.IPUT_CHAR, Opcode.IPUT_SHORT,
)
private val CTOR_CALLS = setOf(Opcode.INVOKE_DIRECT, Opcode.INVOKE_DIRECT_RANGE)

private fun List<Instruction>.branchTargetAt(index: Int): Int {
    val address = IntArray(size + 1)
    forEachIndexed { i, ins -> address[i + 1] = address[i] + ins.codeUnits }
    return address.indexOf(address[index] + (this[index] as OffsetInstruction).codeOffset)
}

@Suppress("unused")
val hideInstagramExploreGridPatch = bytecodePatch(
    name = "Hide the Explore grid",
    description = "Empties the algorithmic grid on Instagram's Search tab while keeping Search, " +
        "recent searches, and results working. Experimental and untested on device.",
    default = false,
) {
    extendWith("extensions/instagram.mpe")
    compatibleWith(InstagramCompatibility.INSTAGRAM)

    execute {
        fun stringAt(code: List<Instruction>, idx: Int): String? {
            val ins = code.getOrNull(idx) ?: return null
            ins.stringLiteral()?.let { return it }
            if (ins.opcode == Opcode.MOVE_RESULT_OBJECT && idx > 0) {
                val call = code[idx - 1].methodRef() ?: return null
                if (call.returnType == "Ljava/lang/String;" &&
                    call.parameterTypes.map(Any::toString) == listOf("I")
                ) {
                    val lit = code.getOrNull(idx - 2) as? com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction
                    if (lit != null) return pooledString(call, lit.narrowLiteral)
                }
            }
            return null
        }

        val parserMatches = mutableListOf<Pair<String, Method>>()
        classDefForEach { classDef ->
            classDef.methods.forEach { m ->
                if (loadsStringOrPooled(m, PAGING_TOKEN) && loadsStringOrPooled(m, SECTIONS)) {
                    parserMatches += classDef.type to m
                }
            }
        }
        val (parserType, parserMethod) = parserMatches.singleOrNull()
            ?: throw PatchException("Hide Explore grid: expected 1 page parser, found ${parserMatches.size}")
        val code = parserMethod.allInstructions()

        fun fieldAfter(key: String, opcode: Opcode, fieldType: String): Pair<FieldReference, Int> {
            val at = code.indices.firstOrNull { stringAt(code, it) == key }
                ?: throw PatchException("Hide Explore grid: missing $key in $parserType->${parserMethod.name}")
            val write = code.drop(at + 1).firstOrNull { it.opcode in FIELD_WRITES }
                ?: throw PatchException("Hide Explore grid: missing field write after $key")
            val field = write.fieldRef()!!
            if (write.opcode != opcode || field.type != fieldType) {
                throw PatchException("Hide Explore grid: unexpected field $field for $key")
            }
            return field to (write as TwoRegisterInstruction).registerB
        }

        val sectionsPair = run {
            val at = code.indices.firstOrNull { stringAt(code, it) == SECTIONS }
                ?: throw PatchException("Hide Explore grid: missing $SECTIONS")
            val next = code.indices.firstOrNull { it > at && stringAt(code, it) != null } ?: code.size
            val listAt = (at until next).firstOrNull { i ->
                val made = code[i].opcode == Opcode.NEW_INSTANCE &&
                    ((code[i] as ReferenceInstruction).reference as TypeReference).type == "Ljava/util/ArrayList;"
                val helper = code.getOrNull(i - 1)?.takeIf { it.opcode == Opcode.INVOKE_STATIC }?.methodRef()
                made || (code[i].opcode == Opcode.MOVE_RESULT_OBJECT && helper != null &&
                    helper.parameterTypes.isEmpty() && helper.returnType == "Ljava/util/ArrayList;")
            }
            if (listAt != null) {
                val listReg = (code[listAt] as OneRegisterInstruction).registerA
                val writes = (at until next).mapNotNull { br ->
                    if (code[br] !is OffsetInstruction) return@mapNotNull null
                    val target = code.branchTargetAt(br)
                    val write = code.getOrNull(target) ?: return@mapNotNull null
                    val field = write.fieldRef() ?: return@mapNotNull null
                    if (write.opcode == Opcode.IPUT_OBJECT && field.type == "Ljava/util/List;" &&
                        (write as TwoRegisterInstruction).registerA == listReg
                    ) field to write.registerB else null
                }.distinctBy { it.first.toString() }
                writes.singleOrNull()
            } else {
                null
            }
        } ?: fieldAfter(SECTIONS, Opcode.IPUT_OBJECT, "Ljava/util/List;")

        val (sections, _) = sectionsPair
        val pageType = sections.definingClass
        val (moreAvailable, _) = fieldAfter(MORE_AVAILABLE, Opcode.IPUT_BOOLEAN, "Z")
        val (autoLoadMore, _) = fieldAfter(AUTO_LOAD_MORE, Opcode.IPUT_BOOLEAN, "Z")

        val hookDef = classDefBy(parserType).methods.singleOrNull {
            it.name == "unsafeParseFromJson" && it.implementation != null
        } ?: throw PatchException("Hide Explore grid: $parserType has no unsafeParseFromJson")
        val hookCode = hookDef.allInstructions()
        val made = hookCode.indices.singleOrNull {
            hookCode[it].opcode == Opcode.NEW_INSTANCE &&
                ((hookCode[it] as ReferenceInstruction).reference as TypeReference).type == pageType
        } ?: throw PatchException("Hide Explore grid: unsafeParseFromJson does not make one $pageType")
        val pageReg = (hookCode[made] as OneRegisterInstruction).registerA
        val returnAt = hookCode.indices.singleOrNull {
            hookCode[it].opcode == Opcode.RETURN_OBJECT && (hookCode[it] as OneRegisterInstruction).registerA == pageReg
        } ?: throw PatchException("Hide Explore grid: expected 1 return-object for $pageType")
        if (pageReg > 15) {
            throw PatchException("Hide Explore grid: page register v$pageReg > v15")
        }

        val setViewType = classDefByOrNull(LOAD_MORE_BUTTON)?.methods?.singleOrNull {
            it.name == "setViewType" && it.parameterTypes.size == 2
        } ?: throw PatchException("Hide Explore grid: missing $LOAD_MORE_BUTTON->setViewType")
        val stateType = setViewType.parameterTypes.first().toString()
        val picker = setViewType.allInstructions().filter { it.opcode == Opcode.INVOKE_STATIC }
            .mapNotNull { it.methodRef() }
            .filter { it.returnType == "Ljava/lang/Integer;" && it.parameterTypes.map(CharSequence::toString) == listOf(stateType) }
            .singleOrNull()?.definingClass
            ?: throw PatchException("Hide Explore grid: expected 1 LoadMoreButton state picker")
        val check = classDefBy(picker).methods.singleOrNull {
            AccessFlags.STATIC.isSet(it.accessFlags) && it.returnType == "Z" &&
                it.parameterTypes.map(CharSequence::toString) == listOf(stateType)
        } ?: throw PatchException("Hide Explore grid: expected 1 LoadMoreButton row check")
        val checkRef = ImmutableMethodReference(picker, check.name, check.parameterTypes, check.returnType)

        val fragment = mutableSetOf<String>().also { out ->
            classDefForEach { cd ->
                if (cd.methods.any { m -> m.allInstructions().any { it.stringLiteral() == EXPLORE_FRAGMENT_TAG } }) {
                    out += cd.type
                }
            }
        }.singleOrNull() ?: throw PatchException("Hide Explore grid: expected 1 Explore fragment")

        fun asksCheck(type: String) = classDefByOrNull(type)?.methods?.any { m ->
            m.allInstructions().any { it.methodRef()?.toString() == checkRef.toString() }
        } == true

        val adapterSite = classDefBy(fragment).methods.flatMap { m ->
            m.allInstructions().withIndex().mapNotNull { (idx, ins) ->
                val ref = ins.methodRef() ?: return@mapNotNull null
                if (ins.opcode in CTOR_CALLS && ref.name == "<init>" &&
                    stateType in ref.parameterTypes.map(CharSequence::toString) && asksCheck(ref.definingClass)
                ) Triple(m, idx, ref) else null
            }
        }.singleOrNull() ?: throw PatchException("Hide Explore grid: expected 1 Explore adapter site")

        val hookMethod = mutableClassDefBy(parserType).methods.single {
            it.name == "unsafeParseFromJson" &&
                it.parameterTypes.map(CharSequence::toString) == hookDef.parameterTypes.map(CharSequence::toString)
        }
        val temp = (0..15).first { it != pageReg }
        fun fref(f: FieldReference) = "${f.definingClass}->${f.name}:${f.type}"
        hookMethod.addInstructionsAtControlFlowLabel(
            returnAt,
            """
                iget-object v$temp, v$pageReg, ${fref(sections)}
                invoke-static { v$temp }, $HIDE_GRID
                move-result v$temp
                if-eqz v$temp, :keep
                new-instance v$temp, Ljava/util/ArrayList;
                invoke-direct { v$temp }, Ljava/util/ArrayList;-><init>()V
                iput-object v$temp, v$pageReg, ${fref(sections)}
                const/4 v$temp, 0x0
                iput-boolean v$temp, v$pageReg, ${fref(moreAvailable)}
                iput-boolean v$temp, v$pageReg, ${fref(autoLoadMore)}
                :keep
                nop
            """,
        )

        val (fragDef, builtIdx, ctorRef) = adapterSite
        val fragMethod = mutableClassDefBy(fragment).methods.single {
            it.name == fragDef.name &&
                it.parameterTypes.map(CharSequence::toString) == fragDef.parameterTypes.map(CharSequence::toString)
        }
        val ctorIns = fragMethod.implementation!!.instructions[builtIdx]
        val offset = 1 + ctorRef.parameterTypes.map(CharSequence::toString)
            .takeWhile { it != stateType }.sumOf { if (it == "J" || it == "D") 2 else 1 }
        val stateReg = when (ctorIns) {
            is RegisterRangeInstruction -> ctorIns.startRegister + offset
            is FiveRegisterInstruction ->
                listOf(ctorIns.registerC, ctorIns.registerD, ctorIns.registerE, ctorIns.registerF, ctorIns.registerG)[offset]
            else -> throw PatchException("Hide Explore grid: unexpected adapter constructor call")
        }
        fragMethod.addInstructions(builtIdx + 1, "invoke-static/range { v$stateReg .. v$stateReg }, $TRACK_STATE")

        var hooked = 0
        mutableClassDefBy(LOAD_MORE_BUTTON).methods.forEach { m ->
            val mCode = m.implementation?.instructions?.toList() ?: return@forEach
            mCode.indices.filter { mCode[it].methodRef()?.toString() == checkRef.toString() }.reversed().forEach { callIdx ->
                val asked = when (val ins = mCode[callIdx]) {
                    is RegisterRangeInstruction -> ins.startRegister
                    else -> (ins as FiveRegisterInstruction).registerC
                }
                val res = mCode.getOrNull(callIdx + 1)
                if (res?.opcode != Opcode.MOVE_RESULT) {
                    throw PatchException("Hide Explore grid: LoadMoreButton drops row check answer")
                }
                val show = (res as OneRegisterInstruction).registerA
                if (asked > 15 || show > 15) {
                    throw PatchException("Hide Explore grid: LoadMoreButton registers exceed v15")
                }
                m.addInstructions(
                    callIdx + 2,
                    """
                        invoke-static { v$asked, v$show }, $LOAD_MORE_ROW
                        move-result v$show
                    """,
                )
                hooked++
            }
        }
        if (hooked != 1) {
            throw PatchException("Hide Explore grid: expected 1 LoadMoreButton row check call, found $hooked")
        }
    }
}
