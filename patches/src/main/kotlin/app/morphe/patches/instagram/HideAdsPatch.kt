/*
 * Copyright 2026 HushGram contributors
 * https://github.com/SysAdminDoc/HushGram (GPL-3.0, commit b7498a4, v0.0.26).
 * Modified for Flyboy Patches: standalone patch without settings UI or extension dependency;
 * off by default until tested on a Pixel 9.
 */
package app.morphe.patches.instagram

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.AccessFlags

private val AD_INJECTOR_STRINGS = listOf("cross_surface_duplicate_ad", "Is ad pod")

@Suppress("unused")
val hideInstagramAdsPatch = bytecodePatch(
    name = "Hide ads (feed injector)",
    description = "Stops Instagram's feed ad injector from inserting sponsored items. " +
        "Experimental and untested on device.",
    default = false,
) {
    compatibleWith(InstagramCompatibility.INSTAGRAM)

    execute {
        val matches = mutableListOf<Triple<String, String, List<String>>>()
        classDefForEach { classDef ->
            classDef.methods.forEach { method ->
                if (AccessFlags.STATIC.isSet(method.accessFlags) &&
                    method.returnType == "Z" &&
                    method.parameterTypes.size == 3 &&
                    AD_INJECTOR_STRINGS.all { loadsStringOrPooled(method, it) }
                ) {
                    matches += Triple(
                        classDef.type,
                        method.name,
                        method.parameterTypes.map(CharSequence::toString),
                    )
                }
            }
        }
        val (type, name, params) = matches.singleOrNull()
            ?: throw PatchException(
                "Hide ads: expected 1 feed ad injector method, found ${matches.size}",
            )
        val method = mutableClassDefBy(type).methods.single {
            it.name == name && it.returnType == "Z" &&
                it.parameterTypes.map(CharSequence::toString) == params
        }
        if (method.localCount() < 1) {
            throw PatchException("Hide ads: $type->$name has no local register for early return")
        }
        method.addInstructions(
            0,
            """
                const/4 v0, 0x0
                return v0
            """,
        )
    }
}
