/*
 * Copyright 2026 Hushfacebook contributors
 * https://github.com/SysAdminDoc/Hushfacebook
 *
 * Modified for Flyboy Patches, 2026: switches are runtime (FlyboySettings); a failed anchor is logged and skipped instead of failing the build
 */
package app.morphe.patches.facebook.chats

import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patches.facebook.misc.extension.EXTENSION_CLASSES
import app.morphe.patches.facebook.misc.extension.facebookExtensionPatch
import app.morphe.patches.facebook.misc.extension.tolerate
import app.morphe.patches.shared.compat.AppCompatibilities
import app.morphe.util.classDefForEachReferencing

/**
 * Keeps Facebook from telling the sender that you've read a chat that opens inside Facebook. See
 * ReadReceiptAnchors.kt for where the hook goes, and the extension's ReadReceipts for when.
 *
 * In the default selection with its switch off, so nothing changes until it's turned on.
 */
private const val PATCH_NAME = "Hide read receipts"

internal val hideReadReceiptsPatch = bytecodePatch {
    dependsOn(facebookExtensionPatch)
    compatibleWith(*AppCompatibilities.facebook())

    execute {
        tolerate(PATCH_NAME) { hideReadReceipts() }
    }
}

/** Puts the hook in Mailbox's one mark-read method. */
internal fun BytecodePatchContext.hideReadReceipts() {
    val found = mutableListOf<Pair<String, String>>()
    // The mark-read holds its name.
    classDefForEachReferencing(strings = listOf(MAILBOX_MARK_READ)) { classDef ->
        if (classDef.type.startsWith(EXTENSION_CLASSES)) return@classDefForEachReferencing
        classDef.methods.filter(::isMailboxMarkRead).forEach { found += classDef.type to it.name }
    }
    val (owner, name) = found.singleOrNull()
        ?: throw PatchException("$READ_RECEIPTS_PATCH: expected one Mailbox mark-read holding \"$MAILBOX_MARK_READ\", found ${found.size}")
    mutableClassDefBy(owner).methods.single { it.name == name && isMailboxMarkRead(it) }.holdBackRead()
}
