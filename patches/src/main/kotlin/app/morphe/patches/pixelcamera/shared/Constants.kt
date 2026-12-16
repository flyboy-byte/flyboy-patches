/*
 * Based on Gamer92000/pixelcamera-patches (GPL-3.0-or-later) and
 * matteomorganti/pixel10pro-camera-patches (GPL-3.0). Modified for Flyboy Patches
 * (2026-12-16): two compatibility sets, one for the structural (version-tolerant)
 * patches and one for the 11.1.040-only feature backports.
 * SPDX-License-Identifier: GPL-3.0-only
 */
package app.morphe.patches.pixelcamera.shared

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility

internal object Constants {
    const val PIXEL_CAMERA_PACKAGE = "com.google.android.GoogleCamera"

    /** The only build the feature backports (Looks, Quick Access, Creator Suite, ...) hook. */
    const val PIXEL_CAMERA_VERSION = "11.1.040.982810059.19"

    /** Google's release-key SHA-256 for Pixel Camera (same for base.apk and every split). */
    private const val PIXEL_CAMERA_SIGNATURE =
        "f0fd6c5b410f25cb25c3b53346c8972fae30f8ee7411df910480ad6b2d60db83"

    private val TARGET_11_1 = AppTarget(
        version = PIXEL_CAMERA_VERSION,
        minSdk = 37,
    )

    /**
     * Patches that find their code by structure (strings, framework calls, method
     * shapes) rather than obfuscated names: "Use third-party gallery", its lock-screen
     * variant, and "Run Add Me without the EdgeTPU".
     *
     * - 11.1.040: gallery fingerprints verified by matteomorganti (static check and CLI run).
     *   Listed first so Morphe Manager recommends it, since the feature backports need it too.
     * - 10.4.117: verified on a Pixel 10 Pro XL by Gamer92000 (patch, install, photo, video).
     * - 11.3.038: not verified. Experimental. The patches fail with a clear error,
     *   not a broken app, if the code shape changed.
     */
    val COMPATIBILITY_PIXEL_CAMERA = Compatibility(
        name = "Pixel Camera",
        packageName = PIXEL_CAMERA_PACKAGE,
        apkFileType = ApkFileType.APKM,
        appIconColor = 0x4285F4,
        signatures = setOf(PIXEL_CAMERA_SIGNATURE),
        targets = listOf(
            TARGET_11_1,
            AppTarget(version = "10.4.117.936816638.14", minSdk = 37),
            AppTarget(version = "11.3.038.1034874806.21", minSdk = 37, isExperimental = true),
            AppTarget(version = "11.3.038.1025013078.20", minSdk = 37, isExperimental = true),
        ),
    )

    /**
     * Patches ported from Akshayykadam/Pixel-Camera through matteomorganti: they hook
     * obfuscated class names of exactly 11.1.040.982810059.19 and fail on purpose on
     * any other build.
     */
    val COMPATIBILITY_PIXEL_CAMERA_11_1 = Compatibility(
        name = "Pixel Camera",
        packageName = PIXEL_CAMERA_PACKAGE,
        apkFileType = ApkFileType.APKM,
        appIconColor = 0x4285F4,
        signatures = setOf(PIXEL_CAMERA_SIGNATURE),
        targets = listOf(TARGET_11_1),
    )
}
