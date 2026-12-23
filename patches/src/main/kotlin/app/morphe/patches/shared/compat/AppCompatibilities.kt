/*
 * Forked from:
 * https://github.com/RookieEnough/De-Vanced/blob/9ac979883a6b6eeab5cefb4fc5d955073f2f2bc2/patches/src/main/kotlin/app/morphe/patches/shared/compat/AppCompatibilities.kt
 * (GPL-3.0), by way of
 * https://github.com/icysymmetra/tiktok-patches-for-morphe/blob/ebf6296845cb889608cdc6681348ccb2e550f2bc/patches/src/main/kotlin/app/morphe/patches/shared/compat/AppCompatibilities.kt
 * and Hushfeed. Those copies cite a ReVanced path that never held this file; `AppTarget` and
 * `ApkFileType` are Morphe's own API.
 *
 * Modified for Hushfacebook (Facebook), 2026. The Facebook target follows
 * https://github.com/andrewliang25/morphe-patches/blob/5db2e57e133aede5297c48b419168cf30fd89953/patches/src/main/kotlin/app/andrewliang/patches/shared/Constants.kt
 * (GPL-3.0, Andrew Liang).
 *
 * Central Morphe `Compatibility` metadata so Morphe Manager shows human-readable app names.
 */
package app.morphe.patches.shared.compat

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility
import app.morphe.patcher.patch.SupportedAbi

internal object AppCompatibilities {
    /** Facebook's brand blue. */
    private const val FACEBOOK_COLOR = 0x0866FF

    const val FACEBOOK_PACKAGE = "com.facebook.katana"

    /**
     * SHA-256 of Facebook's signing certificate (CN=Facebook Corporation, O=Facebook Mobile): the
     * "certificate SHA-256 digest" that `apksigner verify --print-certs` prints for a genuine build.
     * Facebook's own trust table holds the same digest for itself, as
     * `4_nh4M-Z0OVqBVumXiQbM5n3zqUkMmsM3W7BMn7Q_cE`. Morphe Manager holds an APK picked from storage
     * to it and warns before patching one another key signed.
     */
    const val FACEBOOK_SIGNER_SHA256 = "e3f9e1e0cf99d0e56a055ba65e241b3399f7cea524326b0cdd6ec1327ed0fdc1"

    /**
     * SHA-256 of Meta's newer signing certificate (CN=Meta Platforms Inc). Builds from 573 on carry
     * an APK Signature Scheme v3.1 rotation: the original key signs for Android 12L and older, this
     * one for Android 13 and newer, and its lineage is authorized by the original.
     */
    const val META_ROTATED_SIGNER_SHA256 = "911d604446084ca7f4760b775bfc160fa8702441240a7258645d7a72c4312d27"

    /**
     * The newest stable Facebook release declared by Hushfacebook v0.29.0.
     * Kept alongside 589 and 585 so existing installs still patch cleanly.
     */
    const val FACEBOOK_TARGET_VERSION = "591.1.0.61.56"

    /** arm64-v8a 160-640dpi Android 11+ bundle for 591.1.0.61.56. */
    const val FACEBOOK_TARGET_VERSION_CODE = 708120120

    /** armeabi-v7a 320dpi Android 11+ bundle for 591.1.0.61.56. */
    const val FACEBOOK_V7A_TARGET_VERSION_CODE = 708120119

    /** Previous stable release declared by Hushfacebook v0.29.0. */
    const val FACEBOOK_PREVIOUS_VERSION = "589.0.0.103.55"
    const val FACEBOOK_PREVIOUS_VERSION_CODE = 707827137
    const val FACEBOOK_V7A_PREVIOUS_VERSION_CODE = 707827136

    /** Legacy Flyboy-verified 585 build kept for phones that have not updated yet. */
    const val FACEBOOK_LEGACY_VERSION = "585.0.0.47.54"
    const val FACEBOOK_LEGACY_VERSION_CODE = 476015655
    const val FACEBOOK_V7A_LEGACY_VERSION_CODE = 476015543

    /** Facebook's own floor on every declared build, Android 11. */
    const val FACEBOOK_TARGET_MIN_SDK = 30

    fun facebook(): Array<Compatibility> = arrayOf(
        Compatibility(
            name = "Facebook",
            packageName = FACEBOOK_PACKAGE,
            apkFileType = ApkFileType.APKM,
            appIconColor = FACEBOOK_COLOR,
            signatures = setOf(FACEBOOK_SIGNER_SHA256, META_ROTATED_SIGNER_SHA256),
            targets = listOf(
                AppTarget(
                    version = FACEBOOK_TARGET_VERSION,
                    versionCodes = mapOf(
                        SupportedAbi.ARM64_V8A to FACEBOOK_TARGET_VERSION_CODE,
                        SupportedAbi.ARMEABI_V7A to FACEBOOK_V7A_TARGET_VERSION_CODE,
                    ),
                    minSdk = FACEBOOK_TARGET_MIN_SDK,
                ),
                AppTarget(
                    version = FACEBOOK_PREVIOUS_VERSION,
                    versionCodes = mapOf(
                        SupportedAbi.ARM64_V8A to FACEBOOK_PREVIOUS_VERSION_CODE,
                        SupportedAbi.ARMEABI_V7A to FACEBOOK_V7A_PREVIOUS_VERSION_CODE,
                    ),
                    minSdk = FACEBOOK_TARGET_MIN_SDK,
                ),
                AppTarget(
                    version = FACEBOOK_LEGACY_VERSION,
                    versionCodes = mapOf(
                        SupportedAbi.ARM64_V8A to FACEBOOK_LEGACY_VERSION_CODE,
                        SupportedAbi.ARMEABI_V7A to FACEBOOK_V7A_LEGACY_VERSION_CODE,
                    ),
                    minSdk = FACEBOOK_TARGET_MIN_SDK,
                ),
            ),
        ),
    )
}
