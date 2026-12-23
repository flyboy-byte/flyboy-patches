/* Flyboy Patches, 2026. SPDX-License-Identifier: GPL-3.0-only */
package app.morphe.patches.whatsapp

import app.morphe.patcher.Patcher
import app.morphe.patcher.PatcherConfig
import app.morphe.patcher.apk.ApkUtils.applyTo
import app.morphe.patcher.dex.NoOpDexVerifier
import app.morphe.patcher.patch.classDefBy
import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourceXml
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipFile

fun main(arguments: Array<String>) {
    val apk = File(arguments.firstOrNull() ?: error("Usage: <base.apk>")).canonicalFile
    check(apk.isFile) { "Missing APK: $apk" }
    val workspace = Files.createTempDirectory("wa-clone-").toFile()
    val fixture = patch {
        dependsOn(cloneWhatsAppPatch, shareMultiplePhotosPatch)
        execute {
            val helper = classDefBy("LX/CjE;").methods.single { it.name == "A06" }
            val strings = helper.implementation!!.instructions.mapNotNull { ins ->
                if (ins.opcode == Opcode.CONST_STRING || ins.opcode == Opcode.CONST_STRING_JUMBO) {
                    ((ins as ReferenceInstruction).reference as? StringReference)?.string
                } else {
                    null
                }
            }
            check("com.whatsapp.morphe" in strings) {
                "Expected LX/CjE;->A06 to target com.whatsapp.morphe, got: $strings"
            }
            check("com.whatsapp" !in strings) {
                "LX/CjE;->A06 still contains hardcoded com.whatsapp: $strings"
            }
            val appId = classDefBy("LX/00X;").methods.single { it.name == "A00" }
            val appIdStrings = appId.implementation!!.instructions.mapNotNull { ins ->
                if (ins.opcode == Opcode.CONST_STRING || ins.opcode == Opcode.CONST_STRING_JUMBO) {
                    ((ins as ReferenceInstruction).reference as? StringReference)?.string
                } else {
                    null
                }
            }
            check("com.whatsapp.morphe" in appIdStrings && "com.whatsapp" !in appIdStrings) {
                "Expected LX/00X;->A00 to return com.whatsapp.morphe, got: $appIdStrings"
            }
            resourceXml("AndroidManifest.xml").use { manifest ->
                check(manifest.root.attribute("package") == "com.whatsapp.morphe")
                val badAuths = manifest.elements("provider")
                    .mapNotNull { it.attribute("android:authorities") }
                    .filter {
                        it.startsWith("com.whatsapp.") &&
                            !it.startsWith("com.whatsapp.morphe.") &&
                            !it.startsWith("com.whatsapp.morphe_")
                    }
                    .toList()
                check(badAuths.isEmpty()) { "Unrenamed provider authorities: $badAuths" }
                val badPerms = manifest.elements("permission")
                    .mapNotNull { it.attribute("android:name") }
                    .filter { it.startsWith("com.whatsapp.") && !it.startsWith("com.whatsapp.morphe.") }
                    .toList()
                check(badPerms.isEmpty()) { "Unrenamed permissions: $badPerms" }
            }
            println("Verified: manifest package/providers/permissions + LX/CjE;->A06 rewritten to com.whatsapp.morphe")
        }
    }
    try {
        Patcher(PatcherConfig(apk, workspace, verifier = NoOpDexVerifier)).use { patcher ->
            patcher += setOf(fixture)
            runBlocking {
                patcher().collect { result ->
                    result.exception?.let { throw AssertionError("Failed patch ${result.patch.name}", it) }
                    println("Applied: ${result.patch.name ?: "clone validation assertions"}")
                }
            }
            val result = patcher.get()
            val outApk = workspace.resolve("cloned-unsigned.apk")
            apk.copyTo(outApk, overwrite = true)
            result.applyTo(outApk)

            val sdk = File(System.getenv("ANDROID_HOME") ?: error("ANDROID_HOME missing"))
            val tools = sdk.resolve("build-tools").listFiles()!!.filter { it.isDirectory }.maxBy { it.name }
            val dexDir = workspace.resolve("dex").apply { mkdirs() }
            var dexCount = 0
            ZipFile(outApk).use { zip ->
                zip.entries().asSequence().filter { it.name.endsWith(".dex") }.forEach { entry ->
                    val dexFile = dexDir.resolve(entry.name)
                    zip.getInputStream(entry).use { input -> dexFile.outputStream().use { input.copyTo(it) } }
                    val proc = ProcessBuilder(tools.resolve("dexdump").path, dexFile.absolutePath)
                        .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                        .redirectError(ProcessBuilder.Redirect.INHERIT)
                        .start()
                    check(proc.waitFor() == 0) { "dexdump failed on ${entry.name}" }
                    dexCount++
                }
            }
            println("VERIFIED: Clone WhatsApp + Share multiple photos patched cleanly; dexdump passed $dexCount DEX files")
        }
    } finally {
        workspace.deleteRecursively()
    }
}
