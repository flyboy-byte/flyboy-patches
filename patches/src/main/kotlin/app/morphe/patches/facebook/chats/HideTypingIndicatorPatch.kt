/*
 * Copyright 2026 Hushfacebook contributors
 * https://github.com/SysAdminDoc/Hushfacebook
 *
 * Modified for Flyboy Patches, 2026: switches are runtime (FlyboySettings); a failed anchor is logged and skipped instead of failing the build
 */
package app.morphe.patches.facebook.chats

import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patches.facebook.misc.extension.EXTENSION_CLASSES
import app.morphe.patches.facebook.misc.extension.facebookExtensionPatch
import app.morphe.patches.facebook.misc.extension.tolerate
import app.morphe.patches.facebook.shared.redexOriginalName
import app.morphe.patches.shared.compat.AppCompatibilities
import app.morphe.util.classDefForEachReferencing

/**
 * Keeps Facebook from showing others that you're typing, in chats that open inside Facebook and in
 * comment boxes. See TypingAnchors.kt for where each hook goes, and the extension's TypingIndicator
 * for when.
 *
 * In the default selection with both switches off, so nothing changes until one is turned on.
 */
private const val PATCH_NAME = "Hide typing indicator"

internal val hideTypingIndicatorPatch = bytecodePatch {
    dependsOn(facebookExtensionPatch)
    compatibleWith(*AppCompatibilities.facebook())

    execute {
        tolerate(PATCH_NAME) { hideTypingIndicator() }
    }
}

/** Puts the three hooks in, each on the one method it found. */
internal fun BytecodePatchContext.hideTypingIndicator() {
    val setters = mutableListOf<Pair<String, String>>()
    val runnables = mutableMapOf<String, MutableList<String>>()
    // The send runnables by their kept name, which reads no code, then the setter, which holds its name.
    val sends = setOf(CHAT_SEND_TYPING, COMMENT_SEND_TYPING)
    classDefForEach { classDef ->
        if (classDef.type.startsWith(EXTENSION_CLASSES)) return@classDefForEach
        val original = redexOriginalName(classDef) ?: return@classDefForEach
        if (original in sends) runnables.getOrPut(original) { mutableListOf() } += classDef.type
    }
    classDefForEachReferencing(strings = listOf(MAILBOX_TYPING)) { classDef ->
        if (classDef.type.startsWith(EXTENSION_CLASSES) || redexOriginalName(classDef) in sends) return@classDefForEachReferencing
        classDef.methods.filter(::isMailboxTypingSetter).forEach { setters += classDef.type to it.name }
    }

    val (owner, name) = setters.singleTypingTarget("Mailbox typing setter holding \"$MAILBOX_TYPING\"")
    mutableClassDefBy(owner).methods.single { it.name == name && isMailboxTypingSetter(it) }.sendNotTyping()

    for ((original, holds) in listOf(CHAT_SEND_TYPING to HOLDS_CHAT_TYPING, COMMENT_SEND_TYPING to HOLDS_COMMENT_TYPING)) {
        val type = runnables[original].orEmpty().singleTypingTarget("class Redex names $original")
        mutableClassDefBy(type).methods.filter(::isRunMethod).singleTypingTarget("run() in $type").holdBackTyping(holds)
    }
}
