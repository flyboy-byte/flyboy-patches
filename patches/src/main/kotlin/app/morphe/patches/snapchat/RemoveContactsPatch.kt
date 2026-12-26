/*
 * Copyright 2026 josselinonduty
 * https://github.com/josselinonduty/morphe-patches (GPL-3.0).
 * Modified for Flyboy Patches: standalone patch-time SQL contact filtering (no runtime settings UI).
 */
package app.morphe.patches.snapchat

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch

private const val CONTACT_FILTER = "Lapp/morphe/extension/snapchat/ContactFilter;"

// Anchor: the SELECT entry point of Snap's SQLite driver ("SnapSqliteDBDriver"),
// taking (id, sql, mapper, parameter count, binder). Every Friend/Feed query goes through it.
internal object SqlQueryFingerprint : Fingerprint(
    classFingerprint = Fingerprint(strings = listOf("SnapSqliteDBDriver")),
    returnType = "L",
    parameters = listOf(
        "Ljava/lang/Integer;",
        "Ljava/lang/String;",
        "Lkotlin/jvm/functions/Function1;",
        "I",
        "Lkotlin/jvm/functions/Function1;",
    ),
)

internal val contactFilterHookPatch = bytecodePatch {
    compatibleWith(SNAPCHAT)
    dependsOn(spoofSnapchatSignaturePatch)
    extendWith("extensions/snapchat.mpe")

    execute {
        SqlQueryFingerprint.method.addInstructions(
            0,
            """
                invoke-static/range {p2 .. p2}, $CONTACT_FILTER->rewrite(Ljava/lang/String;)Ljava/lang/String;
                move-result-object p2
            """,
        )
    }
}

internal fun removeContact(mask: Int) = SqlQueryFingerprint.method.prependSnap(
    """
        const/4 v0, 0x$mask
        invoke-static {v0}, $CONTACT_FILTER->enable(I)V
    """,
)
