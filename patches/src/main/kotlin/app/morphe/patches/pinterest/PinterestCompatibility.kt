/*
 * Copyright 2026 browzomje
 * https://github.com/browzomje/browzomje-patches (GPL-3.0, commit 1f8e480).
 * Ported for Flyboy Patches.
 */
package app.morphe.patches.pinterest

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility

internal object PinterestCompatibility {
    val PINTEREST = Compatibility(
        name = "Pinterest",
        packageName = "com.pinterest",
        apkFileType = ApkFileType.APK,
        appIconColor = 0xE60023,
        targets = listOf(
            AppTarget(version = "14.47.0"),
            AppTarget(version = "14.46.0"),
            AppTarget(version = "14.45.0"),
            AppTarget(version = "14.44.0"),
            AppTarget(version = "14.43.0"),
            AppTarget(version = "14.39.0"),
        ),
    )
}
