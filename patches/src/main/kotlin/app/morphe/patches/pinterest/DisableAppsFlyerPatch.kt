/*
 * Copyright 2026 browzomje
 * https://github.com/browzomje/browzomje-patches (GPL-3.0, commit 1f8e480).
 * Modified for Flyboy Patches: default off until tested on device.
 */
package app.morphe.patches.pinterest

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.AccessFlags

private const val APPS_FLYER_LIB = "Lcom/appsflyer/AppsFlyerLib;"

private object AppsFlyerIsStoppedFingerprint : Fingerprint(
    name = "isStopped",
    returnType = "Z",
    parameters = emptyList(),
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    custom = { _, classDef -> classDef.superclass == APPS_FLYER_LIB },
)

private object AppsFlyerInitFingerprint : Fingerprint(
    name = "init",
    returnType = APPS_FLYER_LIB,
    parameters = listOf(
        "Ljava/lang/String;",
        "Lcom/appsflyer/AppsFlyerConversionListener;",
        "Landroid/content/Context;",
    ),
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    custom = { _, classDef -> classDef.superclass == APPS_FLYER_LIB },
)

@Suppress("unused")
val disablePinterestAppsFlyerPatch = bytecodePatch(
    name = "Disable AppsFlyer tracking",
    description = "Neutralizes the AppsFlyer attribution SDK so no install, event, or uninstall data leaves the device.",
    default = false,
) {
    compatibleWith(PinterestCompatibility.PINTEREST)

    execute {
        AppsFlyerIsStoppedFingerprint.methodOrNull?.addInstructions(
            0,
            """
                const/4 v0, 0x1
                return v0
            """,
        )
        AppsFlyerInitFingerprint.methodOrNull?.addInstructions(0, "return-object p0")
    }
}
