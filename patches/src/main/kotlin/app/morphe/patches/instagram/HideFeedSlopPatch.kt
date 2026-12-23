/*
 * Copyright 2026 HushGram contributors
 * https://github.com/SysAdminDoc/HushGram (GPL-3.0, commit b7498a4, v0.0.26).
 * Modified for Flyboy Patches: standalone patch combining FeedReels and FeedSuggestions
 * (Reels carousels, suggested posts/accounts, Threads, surveys, story netego, shopping)
 * with no settings UI bloat.
 */
package app.morphe.patches.instagram

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.string
import app.morphe.patcher.util.addInstructionsAtControlFlowLabel
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.iface.reference.TypeReference

private const val CLIPS_NETEGO = "Lcom/instagram/api/schemas/ClipsNetego;"
private const val FILTER_FEED_ITEM =
    "Lapp/morphe/extension/instagram/ProductivityFilter;->filterFeedItem(Ljava/lang/Object;)Ljava/lang/Object;"

private val EXPECTED_SLOP_KINDS = listOf(
    "CLIPS_NETEGO",
    "EXPLORE_STORY",
    "SUGGESTED_USERS",
    "THREADS_IN_FEED_UNIT",
    "FEED_SURVEY",
)

private object FeedItemParserFingerprint : Fingerprint(
    returnType = "Ljava/lang/Object;",
    parameters = listOf("L"),
    filters = listOf(string("media_or_ad")),
    custom = { method, _ ->
        method.implementation?.instructions?.any {
            ((it as? ReferenceInstruction)?.reference as? StringReference)?.string?.contains("clips_netego") == true
        } == true
    },
)

@Suppress("unused")
val hideInstagramFeedSlopPatch = bytecodePatch(
    name = "Hide Reels and suggested slop in feed",
    description = "Removes Reels carousels, suggested posts/accounts, Threads units, surveys, " +
        "story netego, and shopping rows from Home. Experimental and untested on device.",
    default = false,
) {
    extendWith("extensions/instagram.mpe")
    compatibleWith(InstagramCompatibility.INSTAGRAM)

    execute {
        val parserMatches = FeedItemParserFingerprint.matchAllOrNull().orEmpty()
        val parser = parserMatches.singleOrNull()?.originalMethod
            ?: throw PatchException("Hide feed slop: expected 1 feed item parser, found ${parserMatches.size}")
        val itemTypes = parser.allInstructions()
            .filter { it.opcode == Opcode.NEW_INSTANCE }
            .map { ((it as ReferenceInstruction).reference as TypeReference).type }
            .distinct()
            .filter { type -> classDefByOrNull(type)?.fields?.any { it.type == CLIPS_NETEGO } == true }
        val itemType = itemTypes.singleOrNull()
            ?: throw PatchException("Hide feed slop: expected 1 feed item class with $CLIPS_NETEGO, found $itemTypes")

        val enumHolders = classDefBy(itemType).fields
            .filter { !AccessFlags.STATIC.isSet(it.accessFlags) }
            .mapNotNull { field -> classDefByOrNull(field.type)?.takeIf { it.superclass == "Ljava/lang/Enum;" } }
            .filter { enumClass ->
                val names = enumClass.methods.filter { it.name == "<clinit>" }.flatMap { m ->
                    m.allInstructions().mapNotNull { it.stringLiteral() }
                }.toSet()
                EXPECTED_SLOP_KINDS.all { it in names }
            }
        if (enumHolders.size != 1) {
            throw PatchException(
                "Hide feed slop: expected 1 enum field on $itemType naming slop kinds, found ${enumHolders.size}",
            )
        }

        val item = mutableClassDefBy(itemType)
        val helpers = item.methods.filter { method ->
            AccessFlags.STATIC.isSet(method.accessFlags) &&
                method.returnType == itemType &&
                method.parameterTypes.size == 1 &&
                method.allInstructions().any {
                    ((it as? ReferenceInstruction)?.reference as? MethodReference)?.name == "parseFromJsonParser"
                }
        }
        val helper = helpers.singleOrNull()
            ?: throw PatchException("Hide feed slop: expected 1 static parse helper on $itemType, found ${helpers.size}")
        val returns = helper.implementation!!.instructions.withIndex()
            .filter { it.value.opcode == Opcode.RETURN_OBJECT }
            .map { it.index to (it.value as OneRegisterInstruction).registerA }
        if (returns.isEmpty()) {
            throw PatchException("Hide feed slop: parse helper returns no object")
        }
        returns.asReversed().forEach { (index, reg) ->
            helper.addInstructionsAtControlFlowLabel(
                index,
                """
                    invoke-static/range { v$reg .. v$reg }, $FILTER_FEED_ITEM
                    move-result-object v$reg
                    check-cast v$reg, $itemType
                """,
            )
        }
    }
}
