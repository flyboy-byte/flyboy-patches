/*
 * Copyright 2026 browzomje
 * https://github.com/browzomje/browzomje-patches (GPL-3.0, commit 1f8e480).
 * Modified for Flyboy Patches: default off until tested on device.
 */
package app.morphe.patches.pinterest

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.resourcePatch
import com.android.tools.smali.dexlib2.AccessFlags
import org.w3c.dom.Element

private const val ENGAGE_RECEIVER = "com.pinterest.engage.GoogleEngageBroadcastReceiver"
private const val ENGAGE_ENV_METADATA = "com.google.android.engage.service.ENV"

private object GoogleEngageWorkerCreateWorkFingerprint : Fingerprint(
    definingClass = "Lcom/pinterest/engage/GoogleEngageWorker;",
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    parameters = emptyList(),
    custom = { method, _ -> method.returnType.startsWith("L") && method.returnType.endsWith(";") },
)

private val disableGoogleEngageManifestPatch = resourcePatch {
    compatibleWith(PinterestCompatibility.PINTEREST)
    execute {
        document("AndroidManifest.xml").use { document ->
            val app = document.getElementsByTagName("application").item(0) as Element
            val receivers = app.getElementsByTagName("receiver")
            for (i in receivers.length - 1 downTo 0) {
                val node = receivers.item(i) as Element
                if (node.getAttribute("android:name") == ENGAGE_RECEIVER) node.parentNode.removeChild(node)
            }
            val metas = app.getElementsByTagName("meta-data")
            for (i in metas.length - 1 downTo 0) {
                val node = metas.item(i) as Element
                if (node.getAttribute("android:name") == ENGAGE_ENV_METADATA) node.parentNode.removeChild(node)
            }
        }
    }
}

@Suppress("unused")
val disablePinterestGoogleEngagePatch = bytecodePatch(
    name = "Disable Google Engage",
    description = "Stops Pinterest publishing content to Google Discover, Assistant, and Play Store (manifest receiver + periodic worker).",
    default = false,
) {
    compatibleWith(PinterestCompatibility.PINTEREST)
    dependsOn(disableGoogleEngageManifestPatch)

    execute {
        GoogleEngageWorkerCreateWorkFingerprint.methodOrNull?.addInstructions(
            0,
            """
                const/4 v0, 0x0
                return-object v0
            """,
        )
    }
}
