/*
 * Flyboy Patches
 * https://github.com/flyboy-byte/flyboy-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.patches.gboard.capture

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.patch
import app.morphe.patches.gboard.capture.Constants.COMPATIBILITY_GBOARD

private const val EXTENSION_CLASS = "Lapp/morphe/extension/gboard/capture/TypingCapture;"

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
        "logs are deleted after 7 days. Once an hour the log is also copied to Downloads/gboard-capture/.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_GBOARD)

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
