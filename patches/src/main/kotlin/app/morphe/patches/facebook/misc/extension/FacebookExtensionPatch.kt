/*
 * Copyright 2026 Hushfacebook contributors
 * https://github.com/SysAdminDoC/Hushfacebook
 *
 * Modified for Flyboy Patches, 2026: the Hushfacebook original also merges its shared library. This
 * merges the Facebook extension and tells it, at the start of the application's onCreate, that
 * Facebook has started, so it can find its settings file and publish its launcher shortcut.
 */
package app.morphe.patches.facebook.misc.extension

import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.util.superclassChain

/** The application class the manifest names. A manifest name is never obfuscated. */
internal const val FACEBOOK_APPLICATION = "Lcom/facebook/katana/app/FacebookApplication;"

/** The extension's entry for application start, main screen creation and new intents. */
internal const val FLYBOY_ENTRY = "$EXTENSION_PACKAGE/settings/FlyboyEntry;"

/**
 * Merges the Facebook extension into the APK and hands it the application's start.
 *
 * <p>The call goes in at the start of `onCreate()` of whichever class of the application's hierarchy
 * declares one. Every process Facebook starts builds this application, so the settings file is known
 * in the push service's process too.
 */
val facebookExtensionPatch = bytecodePatch {
    extendWith("extensions/facebook.mpe")

    execute {
        // The chain starts at the application class itself and stops at the first framework class
        // the APK does not carry.
        val declaring = superclassChain(FACEBOOK_APPLICATION)
            .mapNotNull { type -> mutableClassDefByOrNull(type) }
            .firstNotNullOfOrNull { classDef ->
                classDef.methods.singleOrNull { method ->
                    method.name == "onCreate" && method.parameterTypes.isEmpty() &&
                        method.returnType == "V" && method.implementation != null
                }
            } ?: throw PatchException(
                "Neither $FACEBOOK_APPLICATION nor a superclass in the APK declares onCreate()",
            )

        declaring.addInstruction(
            0,
            "invoke-static/range { p0 .. p0 }, $FLYBOY_ENTRY->onApplicationCreate(Landroid/content/Context;)V",
        )
    }
}
