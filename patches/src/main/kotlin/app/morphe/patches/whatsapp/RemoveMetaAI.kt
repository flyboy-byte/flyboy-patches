/*
 * Flyboy Patches, 2026. Anchors (log strings and lookup steps) follow WaEnhancer
 * (https://github.com/Dev4Mod/WaEnhancer, GPL-3.0) at commit
 * 88f9e7dc0854dd101e97248a8eb110835c8ec213 (v1.7.0, 2026-12-09),
 * app/src/main/java/com/wmods/wppenhacer/xposed/core/devkit/Unobfuscator.kt and
 * features/general/{PropsHook,Others}.kt. WaEnhancer hooks at runtime with
 * Xposed and DexKit; this file does the same lookups at patch time and edits the bytecode.
 * Replaces the keyword-guessing versions from MightyMichs-Patches.
 */
package app.morphe.patches.whatsapp

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.StringComparisonType
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.string
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.AccessFlags

private const val PATCH = "Remove Meta AI"

/**
 * Server feature flags WaEnhancer turns off for "Disable Meta AI" (Others.kt, v1.7.0). They are
 * numeric ids read through WhatsApp's boolean flag getter, and can change between versions.
 */
private val META_AI_FLAGS = listOf(7413, 8025, 6251)

/** WhatsApp's boolean server-flag getter (WaEnhancer loadPropsBooleanMethod). */
internal object BooleanPropFingerprint : Fingerprint(
    filters = listOf(string("Unknown BooleanField", StringComparisonType.CONTAINS)),
)

@Suppress("unused")
val removeMetaAIPatch = bytecodePatch(
    name = PATCH,
    description = "Turns off the server flags behind Meta AI's button and entry points. " +
        "Does not delete existing Meta AI chats.",
    default = false,
) {
    compatibleWith(WhatsAppCompatibility.WHATSAPP)

    execute {
        val method = BooleanPropFingerprint.method
        if (method.returnType != "Z") {
            throw PatchException("$PATCH: flag getter ${method.definingClass}->${method.name} returns ${method.returnType}, not boolean")
        }
        val types = method.parameterTypes.map { it.toString() }
        val idIndex = types.indexOfLast { it == "I" }
        if (idIndex < 0) throw PatchException("$PATCH: flag getter has no int id parameter")
        val idRegister = (if (AccessFlags.STATIC.isSet(method.accessFlags)) 0 else 1) +
            types.take(idIndex).sumOf { if (it == "J" || it == "D") 2 else 1 }
        method.requireWaLocals(PATCH, 2)

        val checks = META_AI_FLAGS.joinToString("\n") { id ->
            "const/16 v1, 0x${id.toString(16)}\nif-eq v0, v1, :off"
        }
        method.addInstructionsWithLabels(
            0,
            """
                move/from16 v0, p$idRegister
                $checks
                goto :keep
                :off
                const/4 v0, 0x0
                return v0
            """,
            ExternalLabel("keep", method.getInstruction(0)),
        )
    }
}
