/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/5860
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.patches.youtube.layout.captions

import app.morphe.patcher.patch.listApkEntries
import app.morphe.patcher.patch.resourceFile
import app.morphe.util.inputStreamFromBundledResource

// libass-jni native libraries, unpacked into the patches bundle by the build.
private const val BUNDLE = "nekocap-ass"
private val SUPPORTED_ABIS = setOf("arm64-v8a", "armeabi-v7a", "x86_64")
private val LIBRARIES = listOf("libass.so", "libcaption_ass_bridge.so")

/**
 * Adds the libass-jni native libraries for each ABI the app already has native libraries for.
 *
 * @return If the libraries were added.
 */
internal fun copyNekoCapAssResources(): Boolean {
    val abis = listApkEntries("lib/").mapNotNullTo(mutableSetOf()) { path ->
        path.split('/').getOrNull(1)
    } intersect SUPPORTED_ABIS

    var copied = false
    abis.forEach { abi ->
        // Skip ABIs intentionally omitted from the bundle (e.g. arm64-only Flyboy builds).
        val streams = LIBRARIES.map { library ->
            val path = "lib/$abi/$library"
            path to inputStreamFromBundledResource(BUNDLE, path)
        }
        if (streams.any { it.second == null }) {
            streams.forEach { it.second?.close() }
            return@forEach
        }
        streams.forEach { (path, input) ->
            val file = resourceFile(path, copy = false)
            file.parentFile.mkdirs()
            input!!.use { file.outputStream().use(it::copyTo) }
        }
        copied = true
    }

    return copied
}
