/*
 * Flyboy Patches - standalone patch hiding distraction shortcut pills in Snapchat Chat.
 */
package app.morphe.patches.snapchat

import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod.Companion.toMutable
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter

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
        val activity = mutableClassDefBy(MAIN_ACTIVITY)
        val existing = activity.methods.singleOrNull {
            it.name == "onCreate" &&
                it.parameterTypes.map(CharSequence::toString) == listOf(BUNDLE) &&
                it.returnType == "V" &&
                it.implementation != null
        }
        if (existing != null) {
            existing.addInstruction(
                0,
                "invoke-static/range { p0 .. p0 }, $UI_CHAT_PILLS->watch(Landroid/app/Activity;)V",
            )
        } else {
            val override = ImmutableMethod(
                MAIN_ACTIVITY,
                "onCreate",
                listOf(ImmutableMethodParameter(BUNDLE, null, null)),
                "V",
                AccessFlags.PROTECTED.value,
                null,
                null,
                ImmutableMethodImplementation(2, emptyList(), null, null),
            ).toMutable()
            override.addInstructions(
                0,
                """
                    invoke-super {p0, p1}, ${activity.superclass}->onCreate($BUNDLE)V
                    invoke-static {p0}, $UI_CHAT_PILLS->watch(Landroid/app/Activity;)V
                    return-void
                """,
            )
            activity.methods.add(override)
        }
    }
}
