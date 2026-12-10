/*
 * Copyright 2026 Hushfacebook contributors
 * https://github.com/SysAdminDoc/Hushfacebook
 *
 * Modified for Flyboy Patches, 2026: the Hushfacebook original also merges its shared library and
 * hands the extension the application context. The navigation classes ported here read nothing
 * through a context, so this only merges the Facebook extension.
 */
package app.morphe.patches.facebook.misc.extension

import app.morphe.patcher.patch.bytecodePatch

/** The application class the manifest names. A manifest name is never obfuscated. */
internal const val FACEBOOK_APPLICATION = "Lcom/facebook/katana/app/FacebookApplication;"

/** Merges the Facebook extension into the APK. */
val facebookExtensionPatch = bytecodePatch {
    extendWith("extensions/facebook.mpe")
}
