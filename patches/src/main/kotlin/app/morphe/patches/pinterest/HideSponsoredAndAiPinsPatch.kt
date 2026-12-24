/*
 * Copyright 2026 browzomje
 * https://github.com/browzomje/browzomje-patches (GPL-3.0, commit 1f8e480).
 * Modified for Flyboy Patches: version-proof sponsored & AI-labeled Pin feed filter
 * (no settings UI bloat or version-specific obfuscated class names), default off.
 */
package app.morphe.patches.pinterest

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction

private const val PIN_DETECTOR = "Lapp/morphe/extension/pinterest/PinDetector;"

private object FeedClassFingerprint : Fingerprint(
    strings = listOf(", _items count:"),
)

private object PagedResponseClassFingerprint : Fingerprint(
    strings = listOf("PagedResponse(bookmark="),
)

private object ModelListWithBookmarkClassFingerprint : Fingerprint(
    strings = listOf("ModelListWithBookmark(models="),
)

private object RawGridResponseClassFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    strings = listOf("ParsedResponse(responseItems="),
)

private object FeedConstructorFingerprint : Fingerprint(
    classFingerprint = FeedClassFingerprint,
    name = "<init>",
    returnType = "V",
    custom = { method, _ ->
        method.parameters.size == 4 && method.parameters.count { it.toString() == "Ljava/util/List;" } == 1
    },
)

private object PagedResponseConstructorFingerprint : Fingerprint(
    classFingerprint = PagedResponseClassFingerprint,
    name = "<init>",
    returnType = "V",
    parameters = listOf("Ljava/lang/String;", "Ljava/lang/String;", "Ljava/util/List;"),
)

private object ModelListWithBookmarkConstructorFingerprint : Fingerprint(
    classFingerprint = ModelListWithBookmarkClassFingerprint,
    name = "<init>",
    returnType = "V",
    custom = { method, _ -> method.parameters.firstOrNull()?.type == "Ljava/util/List;" },
)

private object RawGridResponseConstructorFingerprint : Fingerprint(
    classFingerprint = RawGridResponseClassFingerprint,
    name = "<init>",
    returnType = "V",
    parameters = listOf("Ljava/lang/String;", "Ljava/util/List;", "Z"),
)

private object LegacyFeedItemsFingerprint : Fingerprint(
    definingClass = "Lcom/pinterest/legacy/feeds/Feed;",
    returnType = "V",
    parameters = listOf("Ljava/util/List;"),
)

@Suppress("unused")
val hidePinterestSponsoredAndAiPinsPatch = bytecodePatch(
    name = "Hide sponsored and AI-labeled Pins",
    description = "Removes promoted/ad Pins and AI-labeled Pins from Home, search, related, and board feeds before rendering (keeps your own Pins).",
    default = false,
) {
    compatibleWith(PinterestCompatibility.PINTEREST)
    extendWith("extensions/pinterest.mpe")

    execute {
        // 1. GraphQL ParsedResponse: copy-filter before pagination/diff callbacks see the list.
        RawGridResponseConstructorFingerprint.methodOrNull?.let { target ->
            target.addInstructions(
                0,
                """
                    invoke-static/range { p2 .. p2 }, $PIN_DETECTOR->filterCopy(Ljava/util/List;)Ljava/util/List;
                    move-result-object p2
                """,
            )
        }

        // 2. Legacy/search Feed setter: copy-filter before ID index rebuild.
        LegacyFeedItemsFingerprint.methodOrNull?.let { target ->
            target.addInstructions(
                0,
                """
                    invoke-static/range { p1 .. p1 }, $PIN_DETECTOR->filterCopy(Ljava/util/List;)Ljava/util/List;
                    move-result-object p1
                """,
            )
        }

        // 3. Response wrappers: filter list fields in place before every return.
        for (fp in listOf(
            FeedConstructorFingerprint,
            PagedResponseConstructorFingerprint,
            ModelListWithBookmarkConstructorFingerprint,
        )) {
            val method = fp.methodOrNull ?: continue
            val p0 = method.implementation!!.registerCount - (method.parameters.size + 1)
            val instructions = method.implementation!!.instructions.toList()
            val returns = instructions.mapIndexedNotNull { idx, ins ->
                if (ins.opcode == Opcode.RETURN_VOID) idx else null
            }.reversed()
            for (idx in returns) {
                method.addInstructions(
                    idx,
                    "invoke-static/range { v$p0 .. v$p0 }, $PIN_DETECTOR->filterFeed(Ljava/lang/Object;)V",
                )
            }
        }

        // 4. Feed list accessor: re-filter on every read so paginated scrolls stay clean.
        val accessor = FeedConstructorFingerprint.classDefOrNull?.methods?.firstOrNull { candidate ->
            candidate.returnType == "Ljava/util/List;" &&
                candidate.parameters.isEmpty() &&
                candidate.implementation != null
        }
        if (accessor != null) {
            val instructions = accessor.implementation!!.instructions.toList()
            val returns = instructions.mapIndexedNotNull { idx, ins ->
                if (ins.opcode == Opcode.RETURN_OBJECT) idx else null
            }.reversed()
            for (idx in returns) {
                val reg = (instructions[idx] as OneRegisterInstruction).registerA
                accessor.addInstructions(
                    idx,
                    "invoke-static/range { v$reg .. v$reg }, $PIN_DETECTOR->filterList(Ljava/lang/Object;)V",
                )
            }
        }
    }
}
