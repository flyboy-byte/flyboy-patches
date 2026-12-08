/*
 * Flyboy Patches
 * https://github.com/flyboy-byte/flyboy-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.patches.gboard.capture

import app.morphe.patcher.Fingerprint

/**
 * Three methods that carry public Android framework names. R8 keeps those names, so no
 * obfuscated Gboard class letters are needed. Verified: jasonwu1994/Gboard-patches declares
 * `onStartInputView(EditorInfo, Z)V` and `onUpdateSelection(IIIIII)V` by these names on one
 * class in its 18.5.4 targets. Not verified on a real APK: that the three live on the same class
 * and that each fingerprint is unique. A mismatch fails the patch instead of capturing less.
 */
internal object OnUpdateSelectionFingerprint : Fingerprint(
    name = "onUpdateSelection",
    returnType = "V",
    parameters = listOf("I", "I", "I", "I", "I", "I"),
)

internal object OnStartInputViewFingerprint : Fingerprint(
    classFingerprint = OnUpdateSelectionFingerprint,
    name = "onStartInputView",
    returnType = "V",
    parameters = listOf("Landroid/view/inputmethod/EditorInfo;", "Z"),
)

internal object OnFinishInputFingerprint : Fingerprint(
    classFingerprint = OnUpdateSelectionFingerprint,
    name = "onFinishInput",
    returnType = "V",
    parameters = listOf(),
)
