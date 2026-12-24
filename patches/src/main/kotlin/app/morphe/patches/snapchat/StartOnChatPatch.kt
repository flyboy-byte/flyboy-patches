/*
 * Copyright 2026 josselinonduty
 * https://github.com/josselinonduty/morphe-patches (GPL-3.0).
 * Modified for Flyboy Patches: hardcoded Chat launch tab without settings UI bloat.
 */
package app.morphe.patches.snapchat

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import com.android.tools.smali.dexlib2.Opcode

private const val START_TAB = "Lapp/morphe/extension/snapchat/StartTab;"

private object LaunchTabResultFingerprint : Fingerprint(
    name = "toString",
    strings = listOf("NewUserLaunchTabResult(homeTab="),
)

private object TabRestorerFingerprint : Fingerprint(
    strings = listOf("ColdStartTabRestorer"),
)

@Suppress("unused")
val startSnapchatOnChatPatch = snapBytecodePatch(
    name = "Start on Chat",
    description = "Opens Snapchat directly on the Chat tab instead of Camera or the last tab.",
) {
    execute {
        val constructor = LaunchTabResultFingerprint.classDef.methods.single { it.name == "<init>" }
        val end = constructor.implementation!!.instructions.indexOfLast { it.opcode == Opcode.RETURN_VOID }
        constructor.addInstructions(end, "invoke-static/range { p0 .. p0 }, $START_TAB->applyChat(Ljava/lang/Object;)V")

        TabRestorerFingerprint.classDefOrNull?.methods
            ?.single { it.parameterTypes.isEmpty() && it.returnType.startsWith("L") }
            ?.prependSnap(
                """
                    const/4 v0, 0x0
                    return-object v0
                """,
            )
    }
}
