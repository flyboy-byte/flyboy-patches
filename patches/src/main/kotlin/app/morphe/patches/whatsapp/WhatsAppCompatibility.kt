/*
 * Ported from MightyMichs-Patches (GPL-3.0), https://github.com/mich111discord/MightyMichs-Patches
 * file patches/src/main/kotlin/mightymich/morphe/patches/com.whatsapp/WhatsAppCompatibility.kt
 * at commit 3ec12a45a219b7ad35b2431e84419aee7a841ff4 (v1.21.0, 2026-12-09).
 * Modified for Flyboy Patches: package renamed. Research branch, not reviewed for release.
 */
package app.morphe.patches.whatsapp

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility

object WhatsAppCompatibility {
    val WHATSAPP = Compatibility(
        name = "WhatsApp",
        packageName = "com.whatsapp",
        apkFileType = ApkFileType.APK,
        targets = listOf(
            AppTarget(version = "2.26.48.72"),
            AppTarget(version = "2.26.47.82"),
            AppTarget(version = "2.26.46.82"),
            AppTarget(version = "2.26.46.0", isExperimental = true),
            AppTarget(version = "2.26.45.99"),
            AppTarget(version = "2.26.45.93"),
            AppTarget(version = "2.26.43.76"),
            AppTarget(version = "2.26.43.75"),
            AppTarget(version = "2.26.43.74", isExperimental = true),
            AppTarget(version = "2.26.43.72", isExperimental = true),
            AppTarget(version = "2.26.44.70", isExperimental = true),
            AppTarget(version = "2.26.42.70", isExperimental = true),
        ),
        appIconColor = 0x25D366,
    )
}
