/*
 * Flyboy Patches, 2026. Anchors (log strings and lookup steps) follow WaEnhancer
 * (https://github.com/Dev4Mod/WaEnhancer, GPL-3.0) at commit
 * 88f9e7dc0854dd101e97248a8eb110835c8ec213 (v1.7.0, 2026-12-09),
 * app/src/main/java/com/wmods/wppenhacer/xposed/core/devkit/Unobfuscator.kt and
 * features/privacy/{TypingPrivacy,FreezeLastSeen,ViewOnce}.kt. WaEnhancer hooks at runtime with
 * Xposed and DexKit; this file does the same lookups at patch time and edits the bytecode.
 * Replaces the keyword-guessing versions from MightyMichs-Patches.
 */
package app.morphe.patches.whatsapp

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch

@Suppress("unused")
val hideTypingPatch = bytecodePatch(
    name = "Typing indicator",
    description = "Others won't see \"typing…\" or \"recording audio…\" from you. " +
        "Changes what your app sends.",
    default = false,
) {
    compatibleWith(WhatsAppCompatibility.WHATSAPP)

    execute {
        val method = SendComposingFingerprint.method
        if (method.parameterTypes.none { it.toString() == "I" }) {
            throw PatchException("Typing indicator: ${method.definingClass}->${method.name} has no int parameter")
        }
        val ret = method.returnType
        if (ret != "V") method.requireWaLocals("Typing indicator", if (ret == "J" || ret == "D") 2 else 1)
        method.addInstructions(0, earlyReturn(ret))
    }
}
