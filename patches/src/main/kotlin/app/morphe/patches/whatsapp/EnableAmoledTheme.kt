/*
 * Ported from MightyMichs-Patches (GPL-3.0), https://github.com/mich111discord/MightyMichs-Patches
 * file patches/src/main/kotlin/mightymich/morphe/patches/com.whatsapp/EnableAmoledTheme.kt
 * at commit 3ec12a45a219b7ad35b2431e84419aee7a841ff4 (v1.21.0, 2026-12-09).
 * Modified for Flyboy Patches: package renamed; the bytecode half (name-matched gates) removed. Not yet tested on a phone.
 */
package app.morphe.patches.whatsapp

import app.morphe.patcher.patch.resourcePatch
import org.w3c.dom.Element

/**
 * Black AMOLED theme for WhatsApp (issue #54).
 *
 * Forces night/dark preference where possible and rewrites common surface /
 * background color resources to pure black (#FF000000) so OLED panels can
 * turn pixels off. Not a full redesign — accent colors and media stay intact.
 *
 * Experimental: resource names drift between builds; soft where possible.
 */
@Suppress("unused")
val enableAmoledThemeResourcePatch = resourcePatch(
    name = "Black AMOLED theme (resources)",
    description = "Sets common background / surface colors to pure black for OLED. " +
        "Use with WhatsApp's dark theme. Experimental.",
    default = false,
) {
    compatibleWith(WhatsAppCompatibility.WHATSAPP)

    execute {
        val pureBlack = "#FF000000"
        // Names commonly used for chat list / conversation chrome across WA builds
        val blackKeys = setOf(
            "primary_surface",
            "primary_surface_elevation",
            "secondary_surface",
            "tertiary_surface",
            "background",
            "background_color",
            "windowBackground",
            "conversation_background",
            "conversation_row_background",
            "panel_background",
            "list_background",
            "gray",
            "gray_light",
            "gray_dark",
            "wds_color_surface",
            "wds_color_background",
            "wds_color_elevated_background",
            "wds_color_chat_background",
            "settings_background",
            "status_bar_color",
            "navigation_bar_color",
            "action_bar_color",
            "toolbar_color",
            "primary_dark",
            "black",
        )

        fun recolor(documentName: String) {
            try {
                document(documentName).use { document ->
                    val colors = document.getElementsByTagName("color")
                    for (i in 0 until colors.length) {
                        val node = colors.item(i) as? Element ?: continue
                        val name = node.getAttribute("name")
                        if (name.isNullOrEmpty()) continue
                        val lower = name.lowercase()
                        if (name in blackKeys ||
                            lower.contains("background") ||
                            lower.contains("surface") ||
                            lower.endsWith("_bg") ||
                            lower.contains("chat_bg") ||
                            lower.contains("panel_bg")
                        ) {
                            // Keep pure red/green status accents alone
                            if (lower.contains("unread") || lower.contains("online") ||
                                lower.contains("accent") || lower.contains("teal") ||
                                lower.contains("green") && !lower.contains("background")
                            ) {
                                continue
                            }
                            node.textContent = pureBlack
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }

        // Default + night / values-night packs when present
        for (path in listOf(
            "res/values/colors.xml",
            "res/values-night/colors.xml",
            "res/values-v31/colors.xml",
            "res/values-night-v31/colors.xml",
        )) {
            recolor(path)
        }
    }
}
