/*
 * Copyright 2026 josselinonduty
 * https://github.com/josselinonduty/morphe-patches (GPL-3.0).
 * Modified for Flyboy Patches: standalone always-on-when-selected location blocking.
 */
package app.morphe.patches.snapchat

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.methodCall
import app.morphe.patcher.patch.resourcePatch

private object LocationProviderFingerprint : Fingerprint(
    returnType = "Ljava/lang/String;",
    parameters = listOf(),
    strings = listOf("fused", "gps", "network"),
    filters = listOf(
        methodCall(definingClass = "Landroid/location/LocationManager;", name = "getAllProviders"),
    ),
)

private val disableLocationComponentsPatch = resourcePatch {
    compatibleWith(SNAPCHAT)
    execute {
        document("AndroidManifest.xml").use {
            it.removeUsesPermissions(setOf("android.permission.ACCESS_MEDIA_LOCATION"))
            it.disableComponents(
                setOf(
                    "com.snap.location.loda.bindings.LodaDaemonService",
                    "com.snap.location.loda.bindings.LodaMainAppMailboxService",
                    "com.snap.location.loda.bindings.GeofenceBroadcastReceiver",
                ),
            )
        }
    }
}

@Suppress("unused")
val disableSnapchatLocationPatch = snapBytecodePatch(
    name = "Disable location",
    description = "Blocks Snapchat Java location provider lookups, removes media location permission, and disables Loda location services.",
) {
    dependsOn(disableLocationComponentsPatch)
    execute {
        LocationProviderFingerprint.method.prependSnap(
            """
                const/4 v0, 0x0
                return-object v0
            """,
        )
    }
}
