/*
 * Copyright (C) 2026 piko <https://github.com/crimera/piko> (GPL-3.0, commit 969c49f).
 * Modified for Flyboy Patches: standalone Compatibility object, marked experimental until
 * tested on a Pixel 9.
 */
package app.morphe.patches.newx

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.Compatibility
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.Method

internal const val NEW_X_FILTER = "Lapp/morphe/extension/newx/ProductivityFilter;"
internal const val NEW_X_SETTINGS = "Lapp/morphe/extension/newx/settings/FlyboyXSettings;"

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

internal fun BytecodePatchContext.markNewXInstalled(stubName: String) {
    val filterClass = mutableClassDefBy(NEW_X_FILTER)
    val method = filterClass.methods.single { it.name == stubName && it.parameterTypes.isEmpty() }
    method.addInstructions(
        0,
        """
            const/4 v0, 0x1
            return v0
        """,
    )
}

internal fun MutableMethod.prependReturnVoidIf(predicateCall: String, label: String) {
    if (paramStartRegister() < 1) {
        throw PatchException("$label: method has no local register for v0 scratch")
    }
    addInstructions(
        0,
        """
            invoke-static {}, $predicateCall
            move-result v0
            if-eqz v0, :flyboy_keep
            return-void
            :flyboy_keep
            nop
        """,
    )
}

internal fun Method.paramStartRegister(): Int {
    val impl = implementation ?: return 0
    val paramWidth =
        parameterTypes.sumOf { if (it.toString() == "J" || it.toString() == "D") 2 else 1 } +
            if (AccessFlags.STATIC.isSet(accessFlags)) 0 else 1
    return impl.registerCount - paramWidth
}
