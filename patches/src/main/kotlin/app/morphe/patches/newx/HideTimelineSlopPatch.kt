/*
 * Copyright (C) 2026 piko <https://github.com/crimera/piko> (GPL-3.0, commit 969c49f).
 * Modified for Flyboy Patches: standalone productivity filter dropping ads, Who to follow,
 * Discover more, and Videos for you from NewX timelines without piko-library or settings UI.
 */
package app.morphe.patches.newx

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.string
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.TypeReference

private const val ITERABLE = "Ljava/lang/Iterable;"
private const val LIST = "Ljava/util/List;"
private const val PRODUCTIVITY_FILTER = "Lapp/morphe/extension/newx/ProductivityFilter;"
private const val FILTER_TIMELINE =
    "$PRODUCTIVITY_FILTER->filterTimelineItems(Ljava/lang/Object;)Ljava/lang/Object;"

private object NewXTimelineSuccessClassFingerprint : Fingerprint(
    definingClass = "Lcom/x/urt/",
    filters = listOf(
        string("Success(timelineType="),
        string(", timelineItems="),
    ),
)

private object NewXTimelineSuccessFingerprint : Fingerprint(
    classFingerprint = NewXTimelineSuccessClassFingerprint,
    name = "<init>",
    returnType = "V",
    custom = { method, _ ->
        val params = method.parameterTypes.map(CharSequence::toString)
        params.size == 5 &&
            params.take(3).all { it.startsWith("L") } &&
            params.takeLast(2).all { it == "Z" }
    },
)

private object ImmutableListConverterFingerprint : Fingerprint(
    definingClass = "Lcom/x/",
    parameters = listOf(ITERABLE),
    custom = { method, _ ->
        AccessFlags.STATIC.isSet(method.accessFlags) &&
            method.returnType.startsWith("Lkotlinx/collections/immutable/")
    },
)

internal val newXTimelineHookPatch = bytecodePatch {
    extendWith("extensions/newx.mpe")
    compatibleWith(NewXCompatibility.NEW_X)

    execute {
        fun isJavaListType(type: String, visited: MutableSet<String> = mutableSetOf()): Boolean {
            if (type == LIST) return true
            if (!type.startsWith("L") || !visited.add(type)) return false
            val def = classDefByOrNull(type) ?: return false
            return def.interfaces.any { isJavaListType(it, visited) } ||
                def.superclass?.let { isJavaListType(it, visited) } == true
        }

        val converterMatches = ImmutableListConverterFingerprint.matchAllOrNull().orEmpty()
        val converter = converterMatches.mapNotNull { match ->
            val m = match.originalMethod
            val code = m.implementation?.instructions?.toList() ?: return@mapNotNull null
            if (!isJavaListType(m.returnType)) return@mapNotNull null
            val instanceChecks = code.count {
                it.opcode == Opcode.INSTANCE_OF &&
                    ((it as? ReferenceInstruction)?.reference as? TypeReference)?.type == m.returnType
            }
            if (instanceChecks != 1) return@mapNotNull null
            val fallbacks = code.mapNotNull { ins ->
                val ref = (ins as? ReferenceInstruction)?.reference as? MethodReference ?: return@mapNotNull null
                ref.takeIf {
                    ins.opcode == Opcode.INVOKE_STATIC &&
                        it.definingClass == m.definingClass &&
                        it.parameterTypes.map(CharSequence::toString) == listOf(ITERABLE) &&
                        isJavaListType(it.returnType)
                }
            }
            if (fallbacks.size == 1) m else null
        }.singleOrNull()
            ?: throw PatchException("NewX timeline hook: expected 1 immutable-list converter")

        val filterClass = mutableClassDefBy(PRODUCTIVITY_FILTER)
        val stub = filterClass.methods.single { it.name == "toImmutableList" && it.parameterTypes.size == 1 }
        stub.addInstructions(
            0,
            """
                check-cast p0, $ITERABLE
                invoke-static/range { p0 .. p0 }, ${converter.definingClass}->${converter.name}($ITERABLE)${converter.returnType}
                move-result-object p0
                return-object p0
            """,
        )

        val successMatches = NewXTimelineSuccessFingerprint.matchAllOrNull().orEmpty()
        val success = successMatches.singleOrNull()
            ?: throw PatchException(
                "NewX timeline hook: expected 1 timeline Success constructor, found ${successMatches.size}",
            )
        val method = success.method
        val itemsReg = method.paramStartRegister() + 2
        method.addInstructions(
            0,
            """
                invoke-static/range { v$itemsReg .. v$itemsReg }, $FILTER_TIMELINE
                move-result-object v$itemsReg
            """,
        )
    }
}

@Suppress("unused")
val newXHideTimelineSlopPatch = bytecodePatch(
    name = "NewX: Hide ads and timeline slop",
    description = "Removes promoted posts/ads, Who to follow, Discover more, Videos for you " +
        "carousels, and AI-disclosed posts from NewX timelines.",
    default = false,
) {
    extendWith("extensions/newx.mpe")
    compatibleWith(NewXCompatibility.NEW_X)
    dependsOn(newXTimelineHookPatch)

    execute {
        val filterClass = mutableClassDefBy(PRODUCTIVITY_FILTER)
        val flagMethod = filterClass.methods.single {
            it.name == "hideSlopEnabled" && it.parameterTypes.isEmpty()
        }
        flagMethod.addInstructions(
            0,
            """
                const/4 v0, 0x1
                return v0
            """,
        )
    }
}
