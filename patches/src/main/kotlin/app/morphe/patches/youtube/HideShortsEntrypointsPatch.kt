/*
 * Flyboy Patches - standalone YouTube Shorts shortcut & widget removal.
 * Idempotent XML patch: stacks cleanly even if official Morphe's "Hide Shorts components" also runs.
 */
package app.morphe.patches.youtube

import app.morphe.patcher.patch.resourcePatch
import org.w3c.dom.Element

private fun org.w3c.dom.Document.removeElementByAttribute(attrName: String, attrValue: String) {
    val all = getElementsByTagName("*")
    for (i in all.length - 1 downTo 0) {
        val node = all.item(i) as? Element ?: continue
        if (node.getAttribute(attrName) == attrValue) {
            node.parentNode?.removeChild(node)
        }
    }
}

@Suppress("unused")
val hideShortsEntrypointsPatch = resourcePatch(
    name = "Hide Shorts shortcut & widget",
    description = "Removes the Shorts launcher long-press shortcut and widget button. Safe to stack with official Morphe Patches.",
    default = false,
) {
    compatibleWith(YouTubeCompatibility.YOUTUBE)

    execute {
        document("res/xml/main_shortcuts.xml").use { doc ->
            doc.removeElementByAttribute("android:shortcutId", "shorts-shortcut")
        }
        document("res/layout/appwidget_two_rows.xml").use { doc ->
            doc.removeElementByAttribute("android:id", "@id/button_shorts_container")
        }
    }
}
