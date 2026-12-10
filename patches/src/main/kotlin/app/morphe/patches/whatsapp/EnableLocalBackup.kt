/*
 * Ported from MightyMichs-Patches (GPL-3.0), https://github.com/mich111discord/MightyMichs-Patches
 * file patches/src/main/kotlin/mightymich/morphe/patches/com.whatsapp/EnableLocalBackup.kt
 * at commit 3ec12a45a219b7ad35b2431e84419aee7a841ff4 (v1.21.0, 2026-12-09).
 * Modified for Flyboy Patches: package renamed; the bytecode half (name-matched gates) removed. Not yet tested on a phone.
 */
package app.morphe.patches.whatsapp

import app.morphe.patcher.patch.resourcePatch
import org.w3c.dom.Element

/**
 * Improve local / non-GMS backup friendliness for WhatsApp.
 *
 * What this can do:
 *  - android:allowBackup = true so system / Seedvault style backups are not
 *    blocked by the package flag
 *  - Soft-bypass of client checks that refuse a local backup path when Google
 *    Drive / Play Services look unavailable
 *
 * What this cannot do:
 *  - Replace Google Drive end-to-end (Drive API still needs a working account
 *    stack). Local msgstore.db.crypt* under Android/media/com.whatsapp/WhatsApp
 *    remains the reliable offline path; copy Databases + Media manually.
 *  - Decrypt or merge cloud backups.
 */
@Suppress("unused")
val enableLocalBackupResourcePatch = resourcePatch(
    name = "Enable local backup (manifest)",
    description = "Sets android:allowBackup=true so the package can participate in " +
        "device backup agents (Seedvault / adb). Does not implement Drive.",
    default = false,
) {
    compatibleWith(WhatsAppCompatibility.WHATSAPP)

    execute {
        document("AndroidManifest.xml").use { document ->
            val apps = document.getElementsByTagName("application")
            if (apps.length == 0) return@use
            val app = apps.item(0) as Element
            app.setAttribute("android:allowBackup", "true")
            if (app.hasAttribute("android:fullBackupOnly")) {
                app.setAttribute("android:fullBackupOnly", "false")
            }
        }
    }
}
