/*
 * Copyright 2026 josselinonduty
 * https://github.com/josselinonduty/morphe-patches (GPL-3.0).
 * Modified for Flyboy Patches: filters My AI and Games pills at the shortcut-bar model layer
 * instead of hooking MainActivity.onCreate or walking the view tree.
 */
package app.morphe.patches.snapchat

@Suppress("unused")
val hideChatShortcutPillsPatch = snapBytecodePatch(
    name = "Hide My AI & Games chat pills",
    description = "Removes the My AI and Games shortcut pills from the top bar of Snapchat Chat at the data model layer so friend chats are untouched.",
) {
    dependsOn(shortcutBarHookPatch)
    execute { enableShortcuts(1 or 4) }
}
