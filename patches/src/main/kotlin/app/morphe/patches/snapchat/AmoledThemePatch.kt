/*
 * Copyright 2026 josselinonduty
 * https://github.com/josselinonduty/morphe-patches (GPL-3.0).
 * Modified for Flyboy Patches: standalone patch-time AMOLED dark theme.
 */
package app.morphe.patches.snapchat

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.resourcePatch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod.Companion.toMutable
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.formats.Instruction35c
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter
import org.w3c.dom.Element

private const val AMOLED = "Lapp/morphe/extension/snapchat/Amoled;"
private const val MAIN_ACTIVITY = "Lcom/snap/mushroom/MainActivity;"
private const val THEME = "Landroid/content/res/Resources\$Theme;"
private const val SURFACE = "#ff121212"
private const val RAISED = "#ff1e1e1e"

private object ValdiBackgroundDrawFingerprint : Fingerprint(
    returnType = "V",
    parameters = listOf("Landroid/graphics/Canvas;"),
    custom = { method, classDef ->
        classDef.superclass == "Landroid/graphics/drawable/Drawable;" &&
            classDef.fields.any { it.type == "Landroid/graphics/drawable/GradientDrawable\$Orientation;" } &&
            method.implementation?.instructions?.any {
                ((it as? ReferenceInstruction)?.reference as? MethodReference)?.name == "setColor"
            } == true
    },
)

private val amoledStylePatch = resourcePatch {
    compatibleWith(SNAPCHAT)
    execute {
        val colors = mutableMapOf<String, String>()
        document("res/values/colors.xml").use { doc ->
            val nodes = doc.getElementsByTagName("color")
            for (i in 0 until nodes.length) {
                val el = nodes.item(i) as Element
                colors[el.getAttribute("name")] = el.textContent.trim()
            }
        }
        fun resolve(value: String): String = when {
            value.startsWith("@color/") -> colors[value.substringAfter('/')]?.let(::resolve) ?: value
            value.startsWith("#") && value.length == 7 -> "#ff" + value.substring(1).lowercase()
            else -> value.lowercase()
        }

        lateinit var surface: String
        document("res/values/styles.xml").use { doc ->
            val styles = doc.getElementsByTagName("style")
            val greyLists = (0 until styles.length).map { i ->
                val items = (styles.item(i) as Element).getElementsByTagName("item")
                (0 until items.length).mapNotNull { j ->
                    val item = items.item(j) as Element
                    val resolved = resolve(item.textContent.trim())
                    if (resolved == SURFACE || resolved == RAISED) {
                        item.getAttribute("name") to resolved
                    } else null
                }
            }
            val greys = greyLists.single { it.size > 2 }
            surface = greys.first { (_, color) -> color == SURFACE }.first

            val resources = doc.getElementsByTagName("resources").item(0) as Element
            val overlay = doc.createElement("style")
            overlay.setAttribute("name", "flyboy_snap_amoled")
            greys.forEach { (attribute, _) ->
                val item = doc.createElement("item")
                item.setAttribute("name", attribute)
                item.textContent = "@android:color/black"
                overlay.appendChild(item)
            }
            resources.appendChild(overlay)
        }

        lateinit var surfaceId: String
        document("res/values/public.xml").use { doc ->
            val entries = doc.getElementsByTagName("public")
            surfaceId = (0 until entries.length)
                .map { entries.item(it) as Element }
                .first { it.getAttribute("type") == "attr" && it.getAttribute("name") == surface }
                .getAttribute("id")
        }

        document("AndroidManifest.xml").use { manifest ->
            val app = manifest.getElementsByTagName("application").item(0) as Element
            val meta = manifest.createElement("meta-data")
            meta.setAttribute("android:name", "app.morphe.flyboy.snapchat.amoled.attribute")
            meta.setAttribute("android:value", surfaceId.removePrefix("0x").toInt(16).toString())
            app.appendChild(meta)
        }
    }
}

@Suppress("unused")
val amoledThemePatch = snapBytecodePatch(
    name = "AMOLED dark theme",
    description = "Makes the greys of Snapchat's dark theme true black.",
) {
    dependsOn(amoledStylePatch)
    extendWith("extensions/snapchat.mpe")

    execute {
        val activity = mutableClassDefBy(MAIN_ACTIVITY)
        val name = "onApplyThemeResource"
        check(activity.methods.none { it.name == name }) { "MainActivity already overrides $name" }
        val override = ImmutableMethod(
            MAIN_ACTIVITY,
            name,
            listOf(THEME, "I", "Z").map { ImmutableMethodParameter(it, null, null) },
            "V",
            AccessFlags.PROTECTED.value,
            null,
            null,
            ImmutableMethodImplementation(4, emptyList(), null, null),
        ).toMutable()
        override.addInstructions(
            0,
            """
                invoke-super {p0, p1, p2, p3}, ${activity.superclass}->$name(${THEME}IZ)V
                invoke-static {p0, p1}, $AMOLED->applyTheme(Landroid/content/Context;$THEME)V
                return-void
            """,
        )
        activity.methods.add(override)

        val draw = ValdiBackgroundDrawFingerprint.method
        val setColors = draw.implementation!!.instructions.toList().withIndex().filter { (_, instruction) ->
            ((instruction as? ReferenceInstruction)?.reference as? MethodReference)?.let {
                it.definingClass == "Landroid/graphics/Paint;" && it.name == "setColor"
            } == true
        }
        check(setColors.isNotEmpty()) { "No fill color found in the Valdi background" }
        setColors.asReversed().forEach { (index, instruction) ->
            val color = (instruction as Instruction35c).registerD
            draw.addInstructions(
                index,
                """
                    invoke-static {v$color}, $AMOLED->fill(I)I
                    move-result v$color
                """,
            )
        }
    }
}
