/*
 * Copyright 2026 josselinonduty
 * https://github.com/josselinonduty/morphe-patches (GPL-3.0).
 * Modified for Flyboy Patches: standalone patch-time chat row hiding without settings UI bloat.
 */
package app.morphe.patches.snapchat

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.patch.bytecodePatch

private const val UI_CHAT = "Lapp/morphe/extension/snapchat/UiChatList;"

private object ChatRowBindFingerprint : Fingerprint(
    returnType = "V",
    parameters = listOf("L", "L"),
    strings = listOf("FriendFeedItemViewBinding:onBind"),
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

private fun enableRows(mask: Int) = ChatRowBindFingerprint.method.prependSnap(
    """
        const/4 v0, 0x$mask
        invoke-static {v0}, $UI_CHAT->enable(I)V
    """,
)

@Suppress("unused")
val hideSnapchatMyAiPatch = snapBytecodePatch(
    name = "Hide My AI",
    description = "Removes the My AI row from the Chat list.",
) {
    dependsOn(chatRowHookPatch)
    execute { enableRows(1) }
}

@Suppress("unused")
val hideTeamSnapchatPatch = snapBytecodePatch(
    name = "Hide Team Snapchat",
    description = "Removes the Team Snapchat row from the Chat list.",
) {
    dependsOn(chatRowHookPatch)
    execute { enableRows(2) }
}
