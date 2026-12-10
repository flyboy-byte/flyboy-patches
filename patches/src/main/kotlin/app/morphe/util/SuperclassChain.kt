/*
 * Copyright 2025 Morphe.
 * https://github.com/MorpheApp/morphe-patches-library
 *
 * Copied from Hushfacebook's BytecodeUtils.kt (https://github.com/SysAdminDoc/Hushfacebook, GPL-3.0),
 * which added it to the Morphe library's utilities. Only this function.
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */
package app.morphe.util

import app.morphe.patcher.patch.BytecodePatchContext

/**
 * The class and its superclasses, nearest first, as far as this context can resolve them and no
 * further than [maxDepth] steps. A cycle, which a damaged dex can carry, ends the walk.
 */
fun BytecodePatchContext.superclassChain(type: String, maxDepth: Int = 20): Sequence<String> = sequence {
    val seen = mutableSetOf<String>()
    var at: String? = type
    var depth = 0
    while (at != null && depth++ < maxDepth && seen.add(at)) {
        yield(at)
        at = classDefByOrNull(at)?.superclass
    }
}
