/*
 * Ported from MightyMichs-Patches (GPL-3.0), https://github.com/mich111discord/MightyMichs-Patches
 * file patches/src/main/kotlin/mightymich/morphe/patches/com.whatsapp/ViewOnceUnlock.kt
 * at commit 3ec12a45a219b7ad35b2431e84419aee7a841ff4 (v1.21.0, 2026-12-09).
 * Modified for Flyboy Patches: package renamed. Research branch, not reviewed for release.
 */
package app.morphe.patches.whatsapp

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch

@Suppress("unused")
val viewOnceUnlockPatch = bytecodePatch(
    name = "View once media",
    description = "Allow reopening and saving view once photos and videos.",
    default = true,
) {
    compatibleWith(WhatsAppCompatibility.WHATSAPP)

    execute {
        val markers = listOf("view_once", "view once", "ViewOnce", "ephemeral_view_once")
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
                    if (method.returnType != "Z") continue
                    if (method.parameterTypes.isNotEmpty()) continue
                    val impl = method.implementation ?: continue
                    if (impl.instructions.count() > 40) continue
                    val text = impl.instructions.joinToString("\n") { it.toString() }
                    if (!text.contains("once", ignoreCase = true) &&
                        !text.contains(marker)
                    ) {
                        continue
                    }
                    // Force "not view-once" / allow view style booleans carefully:
                    // only methods whose names suggest isViewOnce / canViewOnce
                    val n = method.name.lowercase()
                    if (!n.contains("view") && !n.contains("once") && !n.contains("ephemeral")) {
                        continue
                    }
                    try {
                        // isViewOnce → false so media is treated as normal
                        method.addInstructions(
                            0,
                            """
                                const/4 v0, 0x0
                                return v0
                            """,
                        )
                        hits++
                    } catch (_: Exception) {
                    }
                }
            }
        }
        /* soft success: zero hits allowed */
        java.util.logging.Logger.getLogger("ViewOnceUnlock").let { log ->
            if (hits == 0) log.warning("ViewOnceUnlock: 0 methods patched, this patch did nothing on this APK.")
            else log.info("ViewOnceUnlock: patched $hits method(s).")
        }
    }
}
