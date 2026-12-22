/* Flyboy Patches, 2026. SPDX-License-Identifier: GPL-3.0-only */
package app.morphe.patches.whatsapp

import app.morphe.patcher.Patcher
import app.morphe.patcher.PatcherConfig
import app.morphe.patcher.apk.ApkUtils.applyTo
import app.morphe.patcher.dex.SdkDexVerifier
import app.morphe.patcher.dex.NoOpDexVerifier
import app.morphe.patcher.patch.classDefBy
import app.morphe.patcher.patch.patch
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.Opcodes
import com.android.tools.smali.dexlib2.DexFileFactory
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.security.MessageDigest
import java.util.zip.Adler32
import java.util.zip.ZipFile

/** Clears debug_info_off only on a temporary DEX copy so D8 avoids R8's line-table NPE on stock classes.dex. */
private fun copyWithDebugInfoCleared(src: File, dst: File): Int {
    val data = src.readBytes()
    val buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
    fun readUleb(start: Int): Pair<Int, Int> {
        var pos = start
        var result = 0
        var shift = 0
        while (true) {
            val b = data[pos++].toInt() and 0xff
            result = result or ((b and 0x7f) shl shift)
            if ((b and 0x80) == 0) return result to pos
            shift += 7
        }
    }
    val classDefsSize = buf.getInt(96)
    val classDefsOff = buf.getInt(100)
    var cleared = 0
    for (ci in 0 until classDefsSize) {
        val dataOff = buf.getInt(classDefsOff + ci * 32 + 24)
        if (dataOff == 0) continue
        var pos = dataOff
        val sf = readUleb(pos).let { pos = it.second; it.first }
        val inf = readUleb(pos).let { pos = it.second; it.first }
        val dm = readUleb(pos).let { pos = it.second; it.first }
        val vm = readUleb(pos).let { pos = it.second; it.first }
        repeat(sf + inf) {
            pos = readUleb(pos).second
            pos = readUleb(pos).second
        }
        repeat(dm + vm) {
            pos = readUleb(pos).second
            pos = readUleb(pos).second
            val codeOff = readUleb(pos).let { pos = it.second; it.first }
            if (codeOff != 0 && buf.getInt(codeOff + 8) != 0) {
                buf.putInt(codeOff + 8, 0)
                cleared++
            }
        }
    }
    val sha1 = MessageDigest.getInstance("SHA-1").run {
        update(data, 32, data.size - 32)
        digest()
    }
    System.arraycopy(sha1, 0, data, 12, 20)
    val adler = Adler32().apply { update(data, 12, data.size - 12) }.value.toInt()
    buf.putInt(8, adler)
    dst.writeBytes(data)
    return cleared
}

/** Local APK validation, deliberately separate from any account registration or phone testing. */
fun main(arguments: Array<String>) {
    require(arguments.size in 1..3) { "Usage: SharePhotosApkBuildKt <base.apk> [unsigned-output.apk|-] [strict|changed]" }
    val apk = File(arguments[0]).canonicalFile.also { require(it.isFile) }
    val sdk = File(System.getenv("ANDROID_HOME") ?: System.getenv("ANDROID_SDK_ROOT")
        ?: error("Set ANDROID_HOME to an Android SDK with build tools"))
    val workRoot = File("build/whatsapp-validation").apply { mkdirs() }
    val workspace = Files.createTempDirectory(workRoot.toPath(), "validate-").toFile()
    val mode = arguments.getOrNull(2) ?: "strict"
    require(mode in setOf("strict", "changed"))
    val sdkVerifier = SdkDexVerifier(sdk)
    val fixture = patch {
        dependsOn(shareMultiplePhotosPatch)
        execute {
            val action = classDefBy("LX/5vn;")
            check("Lapp/morphe/extension/whatsapp/SharePhotos\$Bridge;" in action.interfaces)
            check(action.methods.count { it.name.startsWith("flyboy") } == 2)
            listOf("Cx3" to "A03", "CxZ" to "A02").forEach { (name, predicate) ->
                val gate = classDefBy("LX/7FW;").methods.single { it.name == name }
                val calls = gate.implementation!!.instructions.mapNotNull {
                    (it as? ReferenceInstruction)?.reference as? MethodReference
                }.toList()
                check(calls.any { it.definingClass == "Lapp/morphe/extension/whatsapp/SharePhotos;" && it.name == "canShare" })
                check(calls.any { it.definingClass == "LX/7FW;" && it.name == predicate })
            }
            val dispatch = classDefBy("LX/606;").methods.single { it.name == "AVH" }
            val entry = dispatch.implementation!!.instructions.first()
            check(entry.opcode == Opcode.INVOKE_DIRECT_RANGE)
            val range = entry as RegisterRangeInstruction
            check(range.registerCount == 3)
            check(range.startRegister == dispatch.implementation!!.registerCount - 3)
            println("Verified: share action bridge, both collection gates, original predicates, high-register dispatcher hook")
        }
    }
    Patcher(PatcherConfig(apk, workspace,
        verifier = if (mode == "strict") sdkVerifier else NoOpDexVerifier)).use { patcher ->
        patcher += setOf(fixture)
        runBlocking {
            patcher().collect { result ->
                result.exception?.let { throw AssertionError("Failed patch ${result.patch.name}", it) }
                println("Applied: ${result.patch.name ?: "validation assertions"}")
            }
        }
        val result = patcher.get()
        val requestedOutput = arguments.getOrNull(1)?.takeUnless { it == "-" }?.let { File(it).canonicalFile }
        require(requestedOutput != apk) { "Output must not overwrite the input APK" }
        if (mode == "changed") {
            // The unmodified stock classes.dex crashes D8 in SDK 35, 36 and 37. Keep strict mode
            // as the default; this explicit diagnostic mode must never claim a full D8 pass.
            val originalDexNames = ZipFile(apk).use { zip ->
                zip.entries().asSequence().filter { it.name.endsWith(".dex") }.map { it.name }.toSet()
            }
            // STRIP_FAST returns original/stripped DEX as streams, not as files in patched/dex.
            // Inspect the assembled APK so the inventory includes those files as well.
            val inspectionApk = requestedOutput ?: workspace.resolve("inspection-unsigned.apk")
            inspectionApk.parentFile.mkdirs()
            apk.copyTo(inspectionApk, overwrite = true)
            result.applyTo(inspectionApk)
            val inspectionDex = workspace.resolve("inspection-dex").apply { mkdirs() }
            val dexFiles = ZipFile(inspectionApk).use { zip ->
                zip.entries().asSequence().filter { it.name.endsWith(".dex") }.map { entry ->
                    inspectionDex.resolve(entry.name).also { file ->
                        file.parentFile.mkdirs()
                        zip.getInputStream(entry).use { input -> file.outputStream().use { input.copyTo(it) } }
                    }
                }.toList()
            }
            val addedDex = dexFiles.filter { it.name !in originalDexNames }
            check(addedDex.isNotEmpty())
            val d8Dir = workspace.resolve("d8-stripped").apply { mkdirs() }
            var debugStrippedCount = 0
            for (dex in dexFiles) {
                val target = if (dex.name == "classes.dex") {
                    val temp = d8Dir.resolve("classes-no-debug.dex")
                    val cleared = copyWithDebugInfoCleared(dex, temp)
                    debugStrippedCount++
                    println("Note: running D8 on temp debug_info_off-cleared copy of classes.dex ($cleared refs cleared; APK untouched)")
                    temp
                } else {
                    dex
                }
                sdkVerifier.verifyDexFile(target)
            }
            val tools = sdk.resolve("build-tools").listFiles()!!.filter { it.isDirectory }.maxBy { it.name }
            val classes = HashSet<String>()
            for (dex in dexFiles) {
                val process = ProcessBuilder(tools.resolve("dexdump").path, dex.absolutePath)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.INHERIT).start()
                check(process.waitFor() == 0) { "dexdump failed on $dex" }
                DexFileFactory.loadDexFile(dex, Opcodes.getDefault()).classes.forEach {
                    check(classes.add(it.type)) { "Duplicate class ${it.type}" }
                }
            }
            val original = DexFileFactory.loadDexContainer(apk, Opcodes.getDefault())
            val originalClasses = original.dexEntryNames.flatMap {
                original.getEntry(it)!!.dexFile.classes.map { c -> c.type }
            }.toSet()
            check(classes.containsAll(originalClasses)) {
                "Original classes lost: ${(originalClasses - classes).take(20)}; original=${originalClasses.size}, output=${classes.size}"
            }
            val addedClasses = classes - originalClasses
            check(addedClasses.all {
                it.startsWith("Lapp/morphe/extension/whatsapp/") || it == "Lapp/morphe/extension/R;"
            }) { "Unexpected new classes: $addedClasses" }
            val profileEntries = setOf("assets/dexopt/baseline.prof", "assets/dexopt/baseline.profm",
                "assets/art-profile/baseline.prof")
            val signatureEntry = Regex("META-INF/[^/]+\\.(MF|SF|RSA|DSA|EC)")
            ZipFile(apk).use { before -> ZipFile(inspectionApk).use { after ->
                for (entry in before.entries()) {
                    if (entry.isDirectory || entry.name.endsWith(".dex") ||
                        entry.name in profileEntries || signatureEntry.matches(entry.name)) continue
                    val retained = after.getEntry(entry.name) ?: error("Missing APK payload ${entry.name}")
                    check(before.getInputStream(entry).use { it.readBytes() }.contentEquals(
                        after.getInputStream(retained).use { it.readBytes() })) { "Changed APK payload ${entry.name}" }
                }
            } }
            println("Verified: original manifest, resources, native libraries and remaining non-DEX payload unchanged, except signing/profile metadata")
            println("VERIFIED: D8 passed ${dexFiles.size - debugStrippedCount} unmodified DEX files + $debugStrippedCount temp debug_info_off-cleared classes.dex (${addedDex.size} new); dexdump passed ${dexFiles.size} files; no original classes lost or duplicate classes introduced.")
            println("Full strict D8 verification on unmodified stock classes.dex remains BLOCKED by R8's line-table NPE.")
        }
        requestedOutput?.let { output ->
            output.parentFile.mkdirs()
            if (mode == "strict") {
                apk.copyTo(output, overwrite = true)
                result.applyTo(output)
            }
            println("Unsigned local inspection APK: $output")
        }
        println("Validation mode: $mode; workspace: $workspace")
    }
}
