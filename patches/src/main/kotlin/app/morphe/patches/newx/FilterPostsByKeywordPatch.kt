/*
 * Copyright (C) 2026 piko <https://github.com/crimera/piko> (GPL-3.0).
 * Modified for Flyboy Patches: standalone patch-time keyword filter using a Morphe patch option
 * instead of an in-app Fragment UI.
 */
package app.morphe.patches.newx

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.stringOption
import app.morphe.patcher.string
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.MethodImplementationBuilder
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter

private const val PRODUCTIVITY_FILTER = "Lapp/morphe/extension/newx/ProductivityFilter;"
private const val STRING_DESCRIPTOR = "Ljava/lang/String;"

private object TimelinePostModelFingerprint : Fingerprint(
    definingClass = "Lcom/x/models/timelines/items/",
    name = "toString",
    returnType = STRING_DESCRIPTOR,
    parameters = emptyList(),
    filters = listOf(
        string("UrtTimelinePost(postResult="),
        string(", promotedMetadata="),
    ),
)

@Suppress("unused")
val newXFilterPostsByKeywordPatch = bytecodePatch(
    name = "NewX: Filter posts by keyword",
    description = "Adds a live keyword filter toggle and editable word list to Flyboy X Settings (optionally seeded here).",
    default = false,
) {
    extendWith("extensions/newx.mpe")
    compatibleWith(NewXCompatibility.NEW_X)
    dependsOn(newXSettingsMenuPatch, newXTimelineHookPatch)

    val blockedKeywords by stringOption(
        key = "blockedKeywords",
        default = "",
        title = "Blocked keywords",
        description = "Comma-separated words or phrases to hide (case-insensitive; whole-word for single words). Example: crypto, giveaway, spoiler",
    )

    execute {
        val postMatches = TimelinePostModelFingerprint.matchAllOrNull().orEmpty()
            .distinctBy { it.originalClassDef.type }
        val postMatch = postMatches.singleOrNull()
            ?: throw PatchException(
                "NewX: Filter posts by keyword: expected 1 UrtTimelinePost model, found ${postMatches.size}",
            )
        val postClass = postMatch.originalClassDef
        val postDescriptor = postClass.type
        val textGetter = postClass.methods.singleOrNull { method ->
            method.name == "getText" &&
                method.parameterTypes.isEmpty() &&
                method.returnType == STRING_DESCRIPTOR
        } ?: throw PatchException(
            "NewX: Filter posts by keyword: expected 1 getText() in $postDescriptor",
        )

        val filterClass = mutableClassDefBy(PRODUCTIVITY_FILTER)

        // Replace getPostText(Object) with a 2-register method (v0 scratch, v1 = p0).
        val oldGetPostText = filterClass.methods.single {
            it.name == "getPostText" && it.parameterTypes.size == 1
        }
        val newGetPostTextImpl = MethodImplementationBuilder(2).apply {
            addInstruction(BuilderInstruction10x(Opcode.NOP))
        }.methodImplementation
        val newGetPostText = MutableMethod(
            ImmutableMethod(
                oldGetPostText.definingClass,
                oldGetPostText.name,
                oldGetPostText.parameterTypes.map { ImmutableMethodParameter(it.toString(), emptySet(), null) },
                oldGetPostText.returnType,
                oldGetPostText.accessFlags,
                oldGetPostText.annotations,
                oldGetPostText.hiddenApiRestrictions,
                newGetPostTextImpl,
            ),
        )
        newGetPostText.addInstructions(
            0,
            """
                instance-of v0, p0, $postDescriptor
                if-eqz v0, :not_post
                check-cast p0, $postDescriptor
                invoke-virtual { p0 }, $postDescriptor->${textGetter.name}()$STRING_DESCRIPTOR
                move-result-object v0
                return-object v0
                :not_post
                const/4 v0, 0x0
                return-object v0
            """,
        )
        filterClass.methods.remove(oldGetPostText)
        filterClass.methods.add(newGetPostText)

        // Wire blocked keywords CSV literal.
        val escapedCsv = blockedKeywords.orEmpty()
            .replace("\r", ",")
            .replace("\n", ",")
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
        val csvMethod = filterClass.methods.single {
            it.name == "blockedKeywordsCsv" && it.parameterTypes.isEmpty()
        }
        csvMethod.addInstructions(
            0,
            """
                const-string v0, "$escapedCsv"
                return-object v0
            """,
        )

        // Flip keyword filtering flag on.
        val flagMethod = filterClass.methods.single {
            it.name == "hideKeywordsEnabled" && it.parameterTypes.isEmpty()
        }
        flagMethod.addInstructions(
            0,
            """
                const/4 v0, 0x1
                return v0
            """,
        )
    }
}
