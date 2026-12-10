/*
 * Ported from MightyMichs-Patches (GPL-3.0), https://github.com/mich111discord/MightyMichs-Patches
 * file patches/src/main/kotlin/mightymich/morphe/patches/com.whatsapp/ModPrefs.kt
 * at commit 3ec12a45a219b7ad35b2431e84419aee7a841ff4 (v1.21.0, 2026-12-09).
 * Modified for Flyboy Patches: package renamed. Research branch, not reviewed for release.
 */
package app.morphe.patches.whatsapp

/** SharedPreferences file and keys for in-app mod toggles (English UI). */
object ModPrefs {
    const val PREFS_NAME = "mightymich_wa"

    const val KEEP_DELETED = "keep_deleted_messages"
    const val HIGHLIGHT_DELETED = "highlight_deleted_messages"
    const val VIEW_ONCE_UNLOCK = "view_once_unlock"
    const val DISABLE_READ_RECEIPTS = "disable_read_receipts"
    const val HIDE_TYPING = "hide_typing"
    const val DISABLE_TELEMETRY = "disable_telemetry"
}
