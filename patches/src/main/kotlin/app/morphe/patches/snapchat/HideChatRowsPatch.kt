/*
 * Copyright 2026 josselinonduty
 * https://github.com/josselinonduty/morphe-patches (GPL-3.0).
 * Modified for Flyboy Patches: standalone patch-time chat row hiding without settings UI bloat.
 */
package app.morphe.patches.snapchat

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.TypeReference

private const val UI_CHAT = "Lapp/morphe/extension/snapchat/UiChatList;"

private object ChatRowBindFingerprint : Fingerprint(
    returnType = "V",
    parameters = listOf("L", "L"),
    strings = listOf("FriendFeedItemViewBinding:onBind"),
)

// Anchor: the static builder of the Chat shortcut bar (Games, Near Me, My AI...), the only one
// that instantiates SendToListPickerIcon.
private object ShortcutBarFingerprint : Fingerprint(
    custom = { method: Method, _ ->
        AccessFlags.STATIC.isSet(method.accessFlags) &&
            method.returnType != "Ljava/util/ArrayList;" &&
            method.parameterTypes.any { it == "Ljava/util/List;" } &&
            (method.implementation?.instructions?.toList() ?: emptyList()).any {
                it.opcode == Opcode.NEW_INSTANCE &&
                    ((it as ReferenceInstruction).reference as? TypeReference)?.type ==
                    "Lcom/snap/modules/send_to_lists/SendToListPickerIcon;"
            }
    },
)

private val chatRowHookPatch = bytecodePatch {
    compatibleWith(SNAPCHAT)
    dependsOn(spoofSnapchatSignaturePatch)
    extendWith("extensions/snapchat.mpe")

    execute {
        ChatRowBindFingerprint.method.prependSnap(
            """
                move-object/from16 v0, p0
                move-object/from16 v1, p1
                invoke-static {v0, v1}, $UI_CHAT->bind(Ljava/lang/Object;Ljava/lang/Object;)V
            """,
        )
    }
}

internal val shortcutBarHookPatch = bytecodePatch {
    compatibleWith(SNAPCHAT)
    dependsOn(spoofSnapchatSignaturePatch)
    extendWith("extensions/snapchat.mpe")

    execute {
        val shortcuts = ShortcutBarFingerprint.method
        val list = "p${shortcuts.parameterTypes.indexOfFirst { it == "Ljava/util/List;" }}"
        shortcuts.addInstructions(
            0,
            """
                invoke-static/range {$list .. $list}, $UI_CHAT->filterShortcuts(Ljava/util/List;)Ljava/util/List;
                move-result-object $list
            """,
        )
    }
}

private fun enableRows(mask: Int) = ChatRowBindFingerprint.method.prependSnap(
    """
        const/4 v0, 0x$mask
        invoke-static {v0}, $UI_CHAT->enable(I)V
    """,
)

internal fun enableShortcuts(mask: Int) = ShortcutBarFingerprint.method.prependSnap(
    """
        const/4 v0, 0x$mask
        invoke-static {v0}, $UI_CHAT->enable(I)V
    """,
)

@Suppress("unused")
val hideSnapchatMyAiPatch = snapBytecodePatch(
    name = "Hide My AI",
    description = "Removes My AI from the Chat list, shortcut bar, and contacts (new chat, send to, search).",
) {
    dependsOn(chatRowHookPatch, shortcutBarHookPatch, contactFilterHookPatch)
    execute {
        enableRows(1)
        enableShortcuts(1)
        removeContact(1)
    }
}

@Suppress("unused")
val hideTeamSnapchatPatch = snapBytecodePatch(
    name = "Hide Team Snapchat",
    description = "Removes Team Snapchat from the Chat list and contacts (new chat, send to, search).",
) {
    dependsOn(chatRowHookPatch, contactFilterHookPatch)
    execute {
        enableRows(2)
        removeContact(2)
    }
}
