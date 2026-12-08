/*
 * Flyboy Patches
 * https://github.com/flyboy-byte/flyboy-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.patches.gboard.capture

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility

internal object Constants {
    val COMPATIBILITY_GBOARD = Compatibility(
        name = "Gboard",
        packageName = "com.google.android.inputmethod.latin",
        apkFileType = ApkFileType.APK,
        appIconColor = 0x1A73E8,
        // Google's two Gboard signing certificate digests, the same pair other Gboard bundles declare.
        signatures = setOf(
            "7ce83c1b71f3d572fed04c8d40c5cb10ff75e6d87d9df6fbd53f0468c2905053",
            "f0fd6c5b410f25cb25c3b53346c8972fae30f8ee7411df910480ad6b2d60db83",
        ),
        targets = listOf(
            // Recommended pin, the build jasonwu1994/Gboard-patches targets.
            AppTarget(version = "18.5.4.993608717-release-arm64-v8a"),
            // Older build several other bundles pin; hooks are expected to match but are untested here.
            AppTarget(version = "18.0.3.954559732-release-arm64-v8a", isExperimental = true),
        ),
    )
}
