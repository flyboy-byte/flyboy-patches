/*
 * Flyboy Patches - standalone patch hiding distraction shortcut pills in Snapchat Chat.
 */
package app.morphe.patches.snapchat

import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.patch.PatchException
import app.morphe.util.superclassChain

private const val MAIN_ACTIVITY = "Lcom/snap/mushroom/MainActivity;"
private const val BUNDLE = "Landroid/os/Bundle;"
private const val UI_CHAT_PILLS = "Lapp/morphe/extension/snapchat/UiChatPills;"

@Suppress("unused")
val hideChatShortcutPillsPatch = snapBytecodePatch(
    name = "Hide My AI & Games chat pills",
    description = "Hides the My AI and Games shortcut pills in the top horizontal bar of Snapchat Chat. Scoped to the top bar so friend chats are untouched.",
) {
    extendWith("extensions/snapchat.mpe")

    execute {
        val declaring = superclassChain(MAIN_ACTIVITY)
            .mapNotNull { mutableClassDefByOrNull(it) }
            .firstNotNullOfOrNull { cls ->
                cls.methods.singleOrNull {
                    it.name == "onCreate" &&
                        it.parameterTypes.map(CharSequence::toString) == listOf(BUNDLE) &&
                        it.returnType == "V" &&
                        it.implementation != null
                }
            } ?: throw PatchException("Hide My AI & Games chat pills: no onCreate(Bundle) on $MAIN_ACTIVITY chain")

        declaring.addInstruction(
            0,
            "invoke-static/range { p0 .. p0 }, $UI_CHAT_PILLS->watch(Landroid/app/Activity;)V",
        )
    }
}
