/*
 * Copyright 2026 HushGram contributors
 * https://github.com/SysAdminDoc/HushGram (GPL-3.0, commit b7498a4, v0.0.26).
 * Modified for Flyboy Patches: standalone Compatibility object, marked experimental until
 * tested on a Pixel 9.
 */
package app.morphe.patches.instagram

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility
import app.morphe.patcher.patch.SupportedAbi

internal object InstagramCompatibility {
    val INSTAGRAM = Compatibility(
        name = "Instagram",
        packageName = "com.instagram.android",
        apkFileType = ApkFileType.APK,
        appIconColor = 0xE1306C,
        signatures = setOf(
            // Original Instagram v3.0 signer (Android 7 to 12L).
            "5f3e50f435583c9ae626302a71f7340044087a7e2c60adacfc254205a993e305",
            // Rotated Meta v3.1 signer (Android 13+).
            "3a10c50c18ba937506c2875e9047be74f8fd8b86fae2ff9feaa50a81fcb4c014",
        ),
        targets = listOf(
            AppTarget(
                version = "459.0.0.47.68",
                versionCodes = mapOf(
                    SupportedAbi.ARM64_V8A to 386513489,
                    SupportedAbi.ARMEABI_V7A to 386513438,
                    SupportedAbi.X86 to 386513440,
                ),
                minSdk = 28,
                isExperimental = true,
            ),
        ),
    )
}
