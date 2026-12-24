/*
 * Copyright 2026 josselinonduty
 * https://github.com/josselinonduty/morphe-patches (GPL-3.0).
 * Ported for Flyboy Patches.
 */
package app.morphe.patches.snapchat

import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourceXml

private const val ORIGINAL_FACTORY = "com.snap.ms.notification.slimprocess.SlimPushAppComponentFactory"
private const val PATCHED_FACTORY = "app.morphe.extension.snapchat.SnapAppComponentFactory"

val spoofSnapchatSignaturePatch = patch(
    name = "Spoof Snapchat signature",
    description = "Required for login on a re-signed Snapchat APK. $SNAPCHAT_BAN_WARNING",
    default = false,
) {
    compatibleWith(SNAPCHAT)
    extendWith("extensions/snapchat.mpe")

    execute {
        resourceXml("AndroidManifest.xml").use { manifest ->
            val app = manifest.elements("application").first()
            val current = app.attribute("android:appComponentFactory")
            check(current == ORIGINAL_FACTORY) { "Unexpected appComponentFactory: '$current'" }
            app.setAttribute("android:appComponentFactory", PATCHED_FACTORY)
        }
    }
}
