/*
 * Flyboy Patches
 * https://github.com/flyboy-byte/flyboy-patches
 *
 * Adds an in-app Flyboy X Settings menu (launcher shortcut "X settings" + long-press top header)
 * modeled on Facebook's FlyboyEntry. Zero manifest or resource edits.
 */
package app.morphe.patches.newx

import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.resourcePatch
import app.morphe.util.superclassChain
import org.w3c.dom.Element

private const val FLYBOY_X_ENTRY = "Lapp/morphe/extension/newx/settings/FlyboyXEntry;"
private const val ANDROID_NS = "http://schemas.android.com/apk/res/android"

private var manifestAppClass: String? = null
private var manifestLauncherActivity: String? = null

private fun resolveClassName(pkg: String, raw: String): String = when {
    raw.startsWith(".") -> pkg + raw
    '.' !in raw -> "$pkg.$raw"
    else -> raw
}

private fun toDescriptor(className: String): String = "L${className.replace('.', '/')};"

private fun Element.hasMainLauncherFilter(): Boolean {
    val filters = getElementsByTagName("intent-filter")
    for (i in 0 until filters.length) {
        val filter = filters.item(i) as Element
        var hasMain = false
        var hasLauncher = false
        val actions = filter.getElementsByTagName("action")
        for (j in 0 until actions.length) {
            if ((actions.item(j) as Element).getAttributeNS(ANDROID_NS, "name") == "android.intent.action.MAIN") {
                hasMain = true
            }
        }
        val categories = filter.getElementsByTagName("category")
        for (j in 0 until categories.length) {
            if ((categories.item(j) as Element).getAttributeNS(ANDROID_NS, "name") == "android.intent.category.LAUNCHER") {
                hasLauncher = true
            }
        }
        if (hasMain && hasLauncher) return true
    }
    return false
}

private val newXManifestTargetsPatch = resourcePatch {
    compatibleWith(NewXCompatibility.NEW_X)
    execute {
        document("AndroidManifest.xml").use { doc ->
            val manifest = doc.documentElement
            val pkg = manifest.getAttribute("package")
            val appNodes = manifest.getElementsByTagName("application")
            val appEl = (0 until appNodes.length).map { appNodes.item(it) as Element }.firstOrNull()
                ?: throw PatchException("NewX: Flyboy Settings menu: missing <application> in AndroidManifest.xml")
            val appName = appEl.getAttributeNS(ANDROID_NS, "name")
            if (appName.isNotBlank()) {
                manifestAppClass = resolveClassName(pkg, appName)
            }

            // Find MAIN/LAUNCHER activity (or activity-alias -> targetActivity).
            val activities = appEl.getElementsByTagName("activity")
            var launcher = (0 until activities.length)
                .map { activities.item(it) as Element }
                .firstOrNull { it.hasMainLauncherFilter() }
                ?.getAttributeNS(ANDROID_NS, "name")
                ?.takeIf { it.isNotBlank() }
                ?.let { resolveClassName(pkg, it) }

            if (launcher == null) {
                val aliases = appEl.getElementsByTagName("activity-alias")
                launcher = (0 until aliases.length)
                    .map { aliases.item(it) as Element }
                    .firstOrNull { it.hasMainLauncherFilter() }
                    ?.getAttributeNS(ANDROID_NS, "targetActivity")
                    ?.takeIf { it.isNotBlank() }
                    ?.let { resolveClassName(pkg, it) }
            }
            manifestLauncherActivity = launcher
        }
        if (manifestAppClass == null) {
            throw PatchException("NewX: Flyboy Settings menu: missing android:name on <application>")
        }
        if (manifestLauncherActivity == null) {
            throw PatchException("NewX: Flyboy Settings menu: could not find MAIN/LAUNCHER activity")
        }
    }
}

@Suppress("unused")
val newXSettingsMenuPatch = bytecodePatch(
    name = "NewX: Flyboy Settings menu",
    description = "Adds an in-app menu (long-press X icon or top header) with live toggles for Grok, tabs, feed filters, keywords, and links.",
    default = false,
) {
    extendWith("extensions/newx.mpe")
    compatibleWith(NewXCompatibility.NEW_X)
    dependsOn(newXManifestTargetsPatch)

    execute {
        val appDesc = toDescriptor(manifestAppClass!!)
        val launcherName = manifestLauncherActivity!!
        val launcherDesc = toDescriptor(launcherName)

        // Hook Application.onCreate()
        val appOnCreate = superclassChain(appDesc)
            .mapNotNull { mutableClassDefByOrNull(it) }
            .firstNotNullOfOrNull { cls ->
                cls.methods.singleOrNull {
                    it.name == "onCreate" && it.parameterTypes.isEmpty() &&
                        it.returnType == "V" && it.implementation != null
                }
            } ?: throw PatchException("NewX: Flyboy Settings menu: no onCreate() on $appDesc chain")
        appOnCreate.addInstruction(
            0,
            "invoke-static/range { p0 .. p0 }, $FLYBOY_X_ENTRY->onApplicationCreate(Landroid/content/Context;)V",
        )

        // Tell FlyboyXEntry the manifest launcher class name for the dynamic shortcut.
        val entryClass = mutableClassDefBy(FLYBOY_X_ENTRY)
        val launcherStub = entryClass.methods.single {
            it.name == "launcherActivityClass" && it.parameterTypes.isEmpty()
        }
        val escapedLauncher = launcherName.replace("\\", "\\\\").replace("\"", "\\\"")
        launcherStub.addInstructions(
            0,
            """
                const-string v0, "$escapedLauncher"
                return-object v0
            """,
        )

        // Hook launcher Activity.onCreate(Bundle)
        val actOnCreate = superclassChain(launcherDesc)
            .mapNotNull { mutableClassDefByOrNull(it) }
            .firstNotNullOfOrNull { cls ->
                cls.methods.singleOrNull {
                    it.name == "onCreate" &&
                        it.parameterTypes.map(CharSequence::toString) == listOf("Landroid/os/Bundle;") &&
                        it.returnType == "V" && it.implementation != null
                }
            } ?: throw PatchException("NewX: Flyboy Settings menu: no onCreate(Bundle) on $launcherDesc chain")
        actOnCreate.addInstruction(
            0,
            "invoke-static/range { p0 .. p0 }, $FLYBOY_X_ENTRY->onActivityCreate(Landroid/app/Activity;)V",
        )

        // Hook launcher Activity.onNewIntent(Intent) when declared in APK.
        val actOnNewIntent = superclassChain(launcherDesc)
            .mapNotNull { mutableClassDefByOrNull(it) }
            .firstNotNullOfOrNull { cls ->
                cls.methods.singleOrNull {
                    it.name == "onNewIntent" &&
                        it.parameterTypes.map(CharSequence::toString) == listOf("Landroid/content/Intent;") &&
                        it.returnType == "V" && it.implementation != null
                }
            }
        actOnNewIntent?.addInstruction(
            0,
            "invoke-static/range { p0 .. p1 }, $FLYBOY_X_ENTRY->onNewIntent(Landroid/app/Activity;Landroid/content/Intent;)V",
        )
    }
}
