/*
 * Copyright (C) 2026 piko <https://github.com/crimera/piko> (GPL-3.0, commit 969c49f).
 * Modified for Flyboy Patches: standalone Compatibility object, marked experimental until
 * tested on a Pixel 9.
 */
package app.morphe.patches.newx

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.Method

internal object NewXCompatibility {
    val NEW_X = Compatibility(
        name = "X (NewX)",
        packageName = "com.twitter.android",
        apkFileType = ApkFileType.APKM,
        appIconColor = 0x000000,
        targets = listOf(
            AppTarget(version = "12.48.1-prod.01", minSdk = 29, isExperimental = true),
            AppTarget(version = "12.47.0-prod.01", minSdk = 29, isExperimental = true),
            AppTarget(version = "12.46.1-prod.01", minSdk = 29, isExperimental = true),
            AppTarget(version = "12.45.1-prod.01", minSdk = 29, isExperimental = true),
        ),
    )
}

internal fun Method.paramStartRegister(): Int {
    val impl = implementation ?: return 0
    val paramWidth =
        parameterTypes.sumOf { if (it.toString() == "J" || it.toString() == "D") 2 else 1 } +
            if (AccessFlags.STATIC.isSet(accessFlags)) 0 else 1
    return impl.registerCount - paramWidth
}
