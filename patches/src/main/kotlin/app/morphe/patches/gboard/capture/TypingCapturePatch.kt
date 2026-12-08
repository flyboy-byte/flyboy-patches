/*
 * Flyboy Patches
 * https://github.com/flyboy-byte/flyboy-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.patches.gboard.capture

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourceXml
import app.morphe.patches.gboard.capture.Constants.COMPATIBILITY_GBOARD

private const val EXTENSION_CLASS = "Lapp/morphe/extension/gboard/capture/TypingCapture;"
private const val SETTINGS_ACTIVITY = "app.morphe.extension.gboard.capture.CaptureSettingsActivity"

/** Registers the capture settings screen as its own launcher entry, so it needs no Gboard UI hooks. */
private val captureSettingsManifestPatch = patch {
    execute {
        resourceXml("AndroidManifest.xml").use { manifest ->
            manifest.elements("application").first().appendChild("activity") {
                setAttribute("android:name", SETTINGS_ACTIVITY)
                setAttribute("android:label", "Typing capture")
                setAttribute("android:exported", "true")
                setAttribute("android:theme", "@android:style/Theme.DeviceDefault.NoActionBar")
                appendChild("intent-filter") {
                    appendChild("action") {
                        setAttribute("android:name", "android.intent.action.MAIN")
                    }
                    appendChild("category") {
                        setAttribute("android:name", "android.intent.category.LAUNCHER")
                    }
                }
            }
        }
    }
}

/**
 * Each hook is one static call at method entry that passes only parameter registers (p0 = this),
 * so no scratch register is touched. The extension takes `Object` and checks `instanceof`.
 *
 * Select "Clone app" with it so the patched copy installs next to Play Gboard.
 * UNBUILT AND UNTESTED: no Android toolchain was available when this was written.
 */
@Suppress("unused")
val typingCapturePatch = patch(
    name = "Typing capture (local)",
    description = "Logs masked typing statistics (touch positions, word length and shape, " +
        "kept or changed by autocorrect, deletes) to the app's private storage. Skips password, " +
        "email, URL, number, name, address and incognito fields. Nothing leaves the phone; " +
        "logs are deleted after 7 days. Adds a \"Typing capture\" app icon with Export to Downloads, " +
        "Pause and Delete controls.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_GBOARD)

    dependsOn(captureSettingsManifestPatch)

    extendWith("extensions/gboard.mpe")

    execute {
        OnStartInputViewFingerprint.method.addInstructions(
            0,
            "invoke-static { p0, p1, p2 }, $EXTENSION_CLASS->onStartInputView(" +
                "Ljava/lang/Object;Landroid/view/inputmethod/EditorInfo;Z)V",
        )
        OnFinishInputFingerprint.method.addInstructions(
            0,
            "invoke-static { p0 }, $EXTENSION_CLASS->onFinishInput(Ljava/lang/Object;)V",
        )
        OnUpdateSelectionFingerprint.method.addInstructions(
            0,
            "invoke-static/range { p0 .. p6 }, $EXTENSION_CLASS->onUpdateSelection(" +
                "Ljava/lang/Object;IIIIII)V",
        )
    }
}
