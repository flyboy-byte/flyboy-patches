/*
 * Ported from MightyMichs-Patches (GPL-3.0), https://github.com/mich111discord/MightyMichs-Patches
 * file patches/src/main/kotlin/mightymich/morphe/patches/com.whatsapp/HideTyping.kt
 * at commit 3ec12a45a219b7ad35b2431e84419aee7a841ff4 (v1.21.0, 2026-12-09).
 * Modified for Flyboy Patches: package renamed. Research branch, not reviewed for release.
 */
package app.morphe.patches.whatsapp

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch

@Suppress("unused")
val hideTypingPatch = bytecodePatch(
    name = "Typing indicator",
    description = "If enabled, others won't see when you are typing.",
    default = false,
) {
    compatibleWith(WhatsAppCompatibility.WHATSAPP)

    execute {
        val markers = listOf("composing", "typing", "record_typing", "send_composing")
        var hits = 0
        for (marker in markers) {
            val defs = try {
                classDefByStrings(marker)
            } catch (_: Exception) {
                emptyList()
            }
            for (def in defs) {
                val clazz = try {
                    mutableClassDefBy(def)
                } catch (_: Exception) {
                    continue
                }
                for (method in clazz.methods) {
                    if (method.returnType != "V") continue
                    val impl = method.implementation ?: continue
                    if (impl.instructions.count() > 80) continue
                    val text = impl.instructions.joinToString("\n") { it.toString() }
                    if (!text.contains(marker) && !text.contains("compos")) continue
                    try {
                        method.addInstructions(0, "return-void")
                        hits++
                    } catch (_: Exception) {
                    }
                }
            }
            if (hits > 0) break
        }
        /* soft success: zero hits allowed */
        java.util.logging.Logger.getLogger("HideTyping").let { log ->
            if (hits == 0) log.warning("HideTyping: 0 methods patched, this patch did nothing on this APK.")
            else log.info("HideTyping: patched $hits method(s).")
        }
    }
}
