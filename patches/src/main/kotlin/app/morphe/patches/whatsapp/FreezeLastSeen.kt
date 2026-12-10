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
import app.morphe.patcher.patch.bytecodePatch

/**
 * Stops WhatsApp telling the server you are online, so your last seen stays where it was and you
 * don't show as online. WhatsApp now has its own "who can see when I'm online" setting; this goes
 * further (nobody sees it) and also changes what your app sends.
 */
@Suppress("unused")
val freezeLastSeenPatch = bytecodePatch(
    name = "Freeze last seen",
    description = "Stops sending \"online\" to the server, so last seen stops updating and you " +
        "never show as online. Changes what your app sends.",
    default = false,
) {
    compatibleWith(WhatsAppCompatibility.WHATSAPP)

    execute {
        val method = SetAvailableFingerprint.method
        val ret = method.returnType
        if (ret != "V") method.requireWaLocals("Freeze last seen", if (ret == "J" || ret == "D") 2 else 1)
        method.addInstructions(0, earlyReturn(ret))
    }
}
