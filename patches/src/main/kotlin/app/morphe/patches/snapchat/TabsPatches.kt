/*
 * Copyright 2026 josselinonduty
 * https://github.com/josselinonduty/morphe-patches (GPL-3.0).
 * Modified for Flyboy Patches: standalone patch-time tab removal without settings UI bloat.
 */
package app.morphe.patches.snapchat

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.resourcePatch
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.WideLiteralInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import org.w3c.dom.Element

private const val UI_TABS = "Lapp/morphe/extension/snapchat/UiTabs;"

private val TAB_CONTAINERS = setOf(
    "ngs_map_icon_container",
    "ngs_community_icon_container",
    "ngs_spotlight_icon_container",
)

private var tabContainerIds = emptySet<Long>()

private val tabContainerIdsPatch = resourcePatch {
    compatibleWith(SNAPCHAT)
    execute {
        document("res/values/public.xml").use { document ->
            val entries = document.getElementsByTagName("public")
            tabContainerIds = (0 until entries.length)
                .map { entries.item(it) as Element }
                .filter { it.getAttribute("type") == "id" && it.getAttribute("name") in TAB_CONTAINERS }
                .map { it.getAttribute("id").removePrefix("0x").toLong(16) }
                .toSet()
        }
        check(tabContainerIds.size == TAB_CONTAINERS.size) { "Tab icon container ids not found" }
    }
}

private object TabListFingerprint : Fingerprint(
    returnType = "Ljava/util/List;",
    parameters = listOf(),
    custom = { _, classDef ->
        classDef.methods
            .flatMap { it.implementation?.instructions ?: emptyList() }
            .mapNotNullTo(mutableSetOf()) { (it as? WideLiteralInstruction)?.wideLiteral }
            .containsAll(tabContainerIds)
    },
)

private object PageTransitionFingerprint : Fingerprint(
    name = "toString",
    strings = listOf("Present(inputGesture="),
)

private object GestureHandlerFingerprint : Fingerprint(
    strings = listOf("Spec is null for gesture "),
)

private val tabListHookPatch = bytecodePatch {
    compatibleWith(SNAPCHAT)
    dependsOn(spoofSnapchatSignaturePatch, tabContainerIdsPatch)
    extendWith("extensions/snapchat.mpe")

    execute {
        val method = TabListFingerprint.method
        val (index, instruction) = method.implementation!!.instructions.withIndex()
            .last { it.value.opcode == Opcode.RETURN_OBJECT }
        val list = (instruction as OneRegisterInstruction).registerA
        method.addInstructions(
            index,
            """
                invoke-static/range { v$list .. v$list }, $UI_TABS->filter(Ljava/util/List;)Ljava/util/List;
                move-result-object v$list
            """,
        )
        redirectRemovedDestinations()
        dropStationaryGestures()
    }
}

private fun redirectRemovedDestinations() {
    val constructor = PageTransitionFingerprint.classDef.methods.single {
        it.name == "<init>" && it.accessFlags and AccessFlags.SYNTHETIC.value == 0
    }
    val source = constructor.parameterTypes.zipWithNext().indexOfFirst { (a, b) -> a == b && a.startsWith("L") }
    val destination = "p${source + 2}"
    constructor.addInstructions(
        0,
        """
            invoke-static { p1, p${source + 1}, $destination }, $UI_TABS->redirect(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;
            move-result-object $destination
            check-cast $destination, ${constructor.parameterTypes[source]}
        """,
    )
}

private fun BytecodePatchContext.dropStationaryGestures() {
    for (method in mutableClassDefBy(GestureHandlerFingerprint.classDef.type).methods) {
        val instructions = method.implementation?.instructions?.toList() ?: continue
        for (index in instructions.indices.reversed()) {
            val reference = (instructions[index] as? ReferenceInstruction)?.reference as? MethodReference
            if (reference?.returnType != "Ljava/util/Collection;" ||
                reference.parameterTypes.lastOrNull() != "Landroid/view/MotionEvent;"
            ) {
                continue
            }
            val result = (instructions[index + 1] as OneRegisterInstruction).registerA
            method.addInstructions(
                index + 2,
                """
                    invoke-static/range { v$result .. v$result }, $UI_TABS->moving(Ljava/util/Collection;)Ljava/util/Collection;
                    move-result-object v$result
                """,
            )
        }
    }
}

private fun hideTabs(mask: Int) = TabListFingerprint.method.prependSnap(
    """
        const/4 v0, 0x$mask
        invoke-static {v0}, $UI_TABS->hide(I)V
    """,
)

@Suppress("unused")
val removeSnapchatMapTabPatch = snapBytecodePatch(
    name = "Remove Map tab",
    description = "Removes the Snap Map tab from the tab bar and blocks swiping to it.",
) {
    dependsOn(tabListHookPatch)
    execute { hideTabs(1) }
}

@Suppress("unused")
val removeSnapchatStoriesTabPatch = snapBytecodePatch(
    name = "Remove Stories tab",
    description = "Removes the Stories/Discover feed tab and blocks swiping to it. Friends' story rings inside Chat stay viewable.",
) {
    dependsOn(tabListHookPatch)
    execute { hideTabs(2) }
}

@Suppress("unused")
val removeSnapchatSpotlightTabPatch = snapBytecodePatch(
    name = "Remove Spotlight tab",
    description = "Removes the Spotlight short-form video tab and blocks swiping to it.",
) {
    dependsOn(tabListHookPatch)
    execute { hideTabs(4) }
}
