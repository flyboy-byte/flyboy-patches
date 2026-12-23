/*
 * Copyright 2026 HushGram contributors
 * https://github.com/SysAdminDoc/HushGram (GPL-3.0, commit b7498a4, v0.0.26).
 * Modified for Flyboy Patches: standalone patch hiding the Threads chip under profile bios
 * without settings UI or extension dependency.
 */
package app.morphe.patches.instagram

import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.util.returnEarly
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.TypeReference

private const val BANNER_TAP = "tap_threads_banner"
private const val BANNER_IMPRESSION = "impression_threads_banner"
private const val USER_SESSION = "Lcom/instagram/common/session/UserSession;"
private const val LIST = "Ljava/util/List;"
private const val LIST_ADD = "Ljava/util/List;->add(Ljava/lang/Object;)Z"

@Suppress("unused")
val hideInstagramThreadsBannerPatch = bytecodePatch(
    name = "Hide the Threads banner",
    description = "Removes the Threads chip shown under Instagram profile bios. " +
        "Experimental and untested on device.",
    default = false,
) {
    compatibleWith(InstagramCompatibility.INSTAGRAM)

    execute {
        val banners = mutableListOf<String>()
        classDefForEach { cd ->
            if (cd.methods.any {
                    it.name == "<init>" &&
                        loadsStringOrPooled(it, BANNER_TAP) &&
                        loadsStringOrPooled(it, BANNER_IMPRESSION)
                }
            ) {
                banners += cd.type
            }
        }
        val banner = banners.singleOrNull()
            ?: throw PatchException("Hide Threads banner: expected 1 Threads banner class, found ${banners.size}")

        val adders = mutableListOf<Pair<String, com.android.tools.smali.dexlib2.iface.Method>>()
        classDefForEach { cd ->
            cd.methods.forEach { method ->
                val takes = method.parameterTypes.map(CharSequence::toString)
                val expectedSize = if (AccessFlags.STATIC.isSet(method.accessFlags)) 4 else 3
                if (method.returnType != "V" || takes.size != expectedSize ||
                    takes.firstOrNull() != USER_SESSION || takes.lastOrNull() != LIST
                ) {
                    return@forEach
                }
                val code = method.allInstructions()
                val created = code.indexOfFirst {
                    it.opcode == Opcode.NEW_INSTANCE &&
                        ((it as ReferenceInstruction).reference as? TypeReference)?.type == banner
                }
                if (created >= 0 && code.drop(created).any { it.methodRef()?.toString() == LIST_ADD }) {
                    adders += cd.type to method
                }
            }
        }
        val (ownerType, adderDef) = adders.singleOrNull()
            ?: throw PatchException("Hide Threads banner: expected 1 method adding Threads banner, found ${adders.size}")
        val adder = mutableClassDefBy(ownerType).methods.single {
            it.name == adderDef.name &&
                it.returnType == adderDef.returnType &&
                it.parameterTypes.map(CharSequence::toString) == adderDef.parameterTypes.map(CharSequence::toString)
        }
        adder.returnEarly()
    }
}
