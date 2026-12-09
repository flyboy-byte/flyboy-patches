/*
 * Flyboy Patches
 * https://github.com/flyboy-byte/flyboy-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.patches.gboard.capture

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.classDefByOrNull
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourceXml
import java.util.logging.Logger
import app.morphe.patches.gboard.capture.Constants.COMPATIBILITY_GBOARD

private const val EXTENSION_CLASS = "Lapp/morphe/extension/gboard/capture/TypingCapture;"
private const val INPUT_METHOD_SERVICE = "Landroid/inputmethodservice/InputMethodService;"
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
 * Built in CI; patching logs which classes were hooked (visible in Morphe Manager's patch log).
 */
@Suppress("unused")
val typingCapturePatch = patch(
    name = "Typing capture (local)",
    description = "Logs typing statistics as derived values only (key and delete timing in ranges, " +
        "word lengths, autocorrect kept/changed with kind and edit distance, app name and category) to the app's " +
        "private, no-backup storage. No letters or keys are stored. Skips password, " +
        "email, URL, number, name, address and incognito fields. Nothing leaves the phone; logs " +
        "are kept 14 days. Optional word samples (autocorrect fixes only, common words, 7 days) " +
        "are off by default. Adds a \"Typing capture\" screen with Export to Downloads, Pause and Delete.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_GBOARD)

    dependsOn(captureSettingsManifestPatch)

    extendWith("extensions/gboard.mpe")

    execute {
        // The first version matched these methods by name alone. Morphe takes the FIRST matching
        // method unless validation is on, so if any other class declares a method with the same
        // name and parameters, the hook can land on code the keyboard never runs. Now each method
        // is hooked only on classes that descend from InputMethodService, on the most-derived
        // declaring class (a parent's copy runs via super, so hooking both would double count).
        val log = Logger.getLogger("TypingCapture")
        val hooked = HOOKS.map { hook ->
            val declaring = mutableListOf<String>()
            classDefForEach { classDef ->
                if (classDef.methods.any { hook.matches(it) }) declaring += classDef.type
            }
            val services = declaring.filter { descendsFromInputMethodService(it) }
            val targets = services.filter { host ->
                services.none { other -> other != host && host in ancestors(other) }
            }
            targets.forEach { host ->
                mutableClassDefBy(host).methods.first { hook.matches(it) }.addInstructions(0, hook.smali)
            }
            log.info(
                "Typing capture: ${hook.name} hooked on $targets " +
                    "(declared by ${declaring.size} class(es), ${services.size} keyboard service(s))",
            )
            hook.name to targets
        }.toMap()

        check(hooked.getValue("onUpdateSelection").isNotEmpty() && hooked.getValue("onStartInputView").isNotEmpty()) {
            "Typing capture could not find the keyboard service's onStartInputView/onUpdateSelection: $hooked"
        }
    }
}

private class Hook(val name: String, val parameters: List<String>, val smali: String) {
    fun matches(method: com.android.tools.smali.dexlib2.iface.Method) =
        method.name == name && method.returnType == "V" &&
            method.parameterTypes.map(CharSequence::toString) == parameters
}

private val HOOKS = listOf(
    Hook(
        "onStartInputView",
        listOf("Landroid/view/inputmethod/EditorInfo;", "Z"),
        "invoke-static { p0, p1, p2 }, $EXTENSION_CLASS->onStartInputView(" +
            "Ljava/lang/Object;Landroid/view/inputmethod/EditorInfo;Z)V",
    ),
    Hook(
        "onFinishInput",
        emptyList(),
        "invoke-static { p0 }, $EXTENSION_CLASS->onFinishInput(Ljava/lang/Object;)V",
    ),
    Hook(
        "onUpdateSelection",
        listOf("I", "I", "I", "I", "I", "I"),
        "invoke-static/range { p0 .. p6 }, $EXTENSION_CLASS->onUpdateSelection(Ljava/lang/Object;IIIIII)V",
    ),
)

/** Superclass chain of [type], nearest first, as far as the APK (and framework name) resolve it. */
private fun ancestors(type: String): List<String> {
    val chain = mutableListOf<String>()
    var current: String? = classDefByOrNull(type)?.superclass
    while (current != null && current !in chain) {
        chain += current
        current = classDefByOrNull(current)?.superclass
    }
    return chain
}

private fun descendsFromInputMethodService(type: String) = INPUT_METHOD_SERVICE in ancestors(type)
