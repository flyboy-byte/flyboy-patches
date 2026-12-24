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

private const val AD_INFO_CLASS = "Lcom/google/android/gms/ads/identifier/AdvertisingIdClient\$Info;"

private object PinterestAdGetIdFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC),
    returnType = "Ljava/lang/String;",
    parameters = emptyList(),
    custom = { method, classDef -> method.name == "getId" && classDef.type == AD_INFO_CLASS },
)

private object PinterestAdLimitTrackingFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC),
    returnType = "Z",
    parameters = emptyList(),
    custom = { method, classDef -> method.name == "isLimitAdTrackingEnabled" && classDef.type == AD_INFO_CLASS },
)

@Suppress("unused")
val neutralizePinterestAdIdPatch = bytecodePatch(
    name = "Neutralize advertising ID",
    description = "Returns an empty Google Advertising ID and forces limit ad tracking.",
    default = false,
) {
    compatibleWith(PinterestCompatibility.PINTEREST)

    execute {
        PinterestAdGetIdFingerprint.method.addInstructions(
            0,
            """
                const-string v0, ""
                return-object v0
            """,
        )
        PinterestAdLimitTrackingFingerprint.method.addInstructions(
            0,
            """
                const/4 v0, 0x1
                return v0
            """,
        )
    }
}
