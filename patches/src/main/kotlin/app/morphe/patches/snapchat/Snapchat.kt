/*
 * Copyright 2026 josselinonduty
 * https://github.com/josselinonduty/morphe-patches (GPL-3.0).
 * Modified for Flyboy Patches: standalone defaults-off Chat-only Snapchat patches.
 */
package app.morphe.patches.snapchat

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.BytecodePatchBuilder
import app.morphe.patcher.patch.Compatibility
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.util.Document
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import com.android.tools.smali.dexlib2.AccessFlags
import org.w3c.dom.Element
import org.w3c.dom.Node

internal const val SNAPCHAT_BAN_WARNING =
    "Experimental and untested on device. Snapchat bans modified apps — use a test account only."

val SNAPCHAT = Compatibility(
    name = "Snapchat",
    packageName = "com.snapchat.android",
    apkFileType = ApkFileType.APKM_REQUIRED,
    appIconColor = 0xFFFC00,
    targets = listOf(
        AppTarget(version = "14.37.0.56"),
        AppTarget(version = "14.33.1.0"),
    ),
)

internal fun snapBytecodePatch(
    name: String,
    description: String,
    default: Boolean = false,
    block: BytecodePatchBuilder.() -> Unit,
) = bytecodePatch(name = name, description = "$description $SNAPCHAT_BAN_WARNING", default = default) {
    compatibleWith(SNAPCHAT)
    dependsOn(spoofSnapchatSignaturePatch)
    block()
}

/** Fails at patch time (not launch) if v0 is not a free local. */
internal fun MutableMethod.prependSnap(smali: String) {
    val argRegisters = parameterTypes.sumOf { if (it.toString() == "J" || it.toString() == "D") 2 else 1 } +
        if (AccessFlags.STATIC.isSet(accessFlags)) 0 else 1
    check(implementation!!.registerCount > argRegisters) { "No free local register in $this" }
    addInstructions(0, smali)
}

private fun Node.androidName() = attributes?.getNamedItem("android:name")?.nodeValue

internal fun Document.removeUsesPermissions(names: Set<String>) {
    val nodes = getElementsByTagName("uses-permission")
    for (i in nodes.length - 1 downTo 0) {
        nodes.item(i).takeIf { it.androidName() in names }?.let { it.parentNode.removeChild(it) }
    }
}

internal fun Document.disableComponents(names: Set<String>) {
    for (tag in listOf("service", "receiver")) {
        val nodes = getElementsByTagName(tag)
        for (i in 0 until nodes.length) {
            (nodes.item(i) as Element).takeIf { it.androidName() in names }?.setAttribute("android:enabled", "false")
        }
    }
}
