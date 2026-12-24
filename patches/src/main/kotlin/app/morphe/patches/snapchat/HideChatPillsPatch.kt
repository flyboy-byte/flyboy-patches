/*
 * Flyboy Patches - standalone patch hiding distraction shortcut pills in Snapchat Chat.
 */
package app.morphe.patches.snapchat

import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.patch.PatchException

private const val MAIN_ACTIVITY = "Lcom/snap/mushroom/MainActivity;"
private const val UI_CHAT_PILLS = "Lapp/morphe/extension/snapchat/UiChatPills;"

@Suppress("unused")
val hideChatShortcutPillsPatch = snapBytecodePatch(
    name = "Hide My AI & Games chat pills",
    description = "Hides the My AI and Games shortcut pills in the top horizontal bar of Snapchat Chat. Scoped to the top bar so friend chats are untouched.",
) {
    extendWith("extensions/snapchat.mpe")

    execute {
        val activity = mutableClassDefBy(MAIN_ACTIVITY)
        val onCreate = activity.methods.singleOrNull {
            it.name == "onCreate" &&
                it.parameterTypes.map(CharSequence::toString) == listOf("Landroid/os/Bundle;") &&
                it.returnType == "V" &&
                it.implementation != null
        } ?: throw PatchException("Hide My AI & Games chat pills: MainActivity.onCreate(Bundle) not found")
        onCreate.addInstruction(
            0,
            "invoke-static/range { p0 .. p0 }, $UI_CHAT_PILLS->watch(Landroid/app/Activity;)V",
        )
    }
}
