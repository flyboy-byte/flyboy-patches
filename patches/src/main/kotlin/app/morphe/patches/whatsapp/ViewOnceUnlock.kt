/*
 * Flyboy Patches, 2026. Anchors (log strings and lookup steps) follow WaEnhancer
 * (https://github.com/Dev4Mod/WaEnhancer, GPL-3.0) at commit
 * 88f9e7dc0854dd101e97248a8eb110835c8ec213 (v1.7.0, 2026-12-09),
 * app/src/main/java/com/wmods/wppenhacer/xposed/core/devkit/Unobfuscator.kt and
 * features/privacy/{TypingPrivacy,FreezeLastSeen,ViewOnce}.kt. WaEnhancer hooks at runtime with
 * Xposed and DexKit; this file does the same lookups at patch time and edits the bytecode.
 * Replaces the keyword-guessing versions from MightyMichs-Patches.
 */
package app.morphe.patches.whatsapp

import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

private const val PATCH = "View once media"

/**
 * Received view-once photos, videos and voice notes open like normal ones, so they can be opened
 * again and saved. Messages you send stay view-once.
 *
 * Same lookup as WaEnhancer: the method holding INSERT_VIEW_ONCE_SQL calls into an interface
 * with two methods; the classes implementing it set the view-once flag with a (I)V method, where
 * 1 means view once. On a received message (key.fromMe false) a 1 is turned into 0.
 */
@Suppress("unused")
val viewOnceUnlockPatch = bytecodePatch(
    name = PATCH,
    description = "Received view-once photos, videos and voice notes open like normal media, so you " +
        "can reopen and save them. Ones you send stay view-once.",
    default = false,
) {
    compatibleWith(WhatsAppCompatibility.WHATSAPP)

    execute {
        fun fail(reason: String): Nothing = throw PatchException("$PATCH: $reason")

        // FMessage, its key field and the key's fromMe flag.
        val fMessage = FMessageFingerprint.classDef
        val refs = messageKeyRefs(fMessage, PATCH)
        val keyRef = refs.keyRef
        val fromMeRef = refs.fromMeRef

        // The two-method interface called from the INSERT_VIEW_ONCE_SQL method.
        val sql = InsertViewOnceFingerprint.method
        val iface = sql.implementation!!.instructions.asSequence()
            .mapNotNull { (it as? ReferenceInstruction)?.reference as? MethodReference }
            .mapNotNull { classDefByOrNull(it.definingClass) }
            .firstOrNull { AccessFlags.INTERFACE.isSet(it.accessFlags) && it.methods.count() == 2 }
            ?: fail("no two-method interface called from ${sql.definingClass}->${sql.name}")

        val implementors = mutableListOf<ClassDef>()
        classDefForEach { c -> if (iface.type in c.interfaces.map { it.toString() }) implementors += c }
        if (implementors.isEmpty()) fail("nothing implements ${iface.type}")

        val setter = iface.methods.singleOrNull {
            it.returnType == "V" && it.parameterTypes.map { p -> p.toString() } == listOf("I")
        } ?: fail("${iface.type} has no single (I)V setter method")

        var patched = 0
        for (impl in implementors) {
            if (!extendsClass(impl.type, fMessage.type)) continue
            val mutable = mutableClassDefBy(impl)
            for (method in mutable.methods) {
                if (method.name != setter.name || method.returnType != "V" ||
                    method.parameterTypes.map { it.toString() } != listOf("I")
                ) continue
                if (method.implementation == null || AccessFlags.STATIC.isSet(method.accessFlags)) continue
                method.requireWaLocals(PATCH, 2)
                method.addInstructionsWithLabels(
                    0,
                    """
                        move/from16 v0, p1
                        const/4 v1, 0x1
                        if-ne v0, v1, :keep
                        move-object/from16 v0, p0
                        iget-object v0, v0, $keyRef
                        if-eqz v0, :keep
                        iget-boolean v1, v0, $fromMeRef
                        if-nez v1, :keep
                        move/16 p1, v1
                    """,
                    ExternalLabel("keep", method.getInstruction(0)),
                )
                patched++
            }
        }
        if (patched == 0) fail("no ${setter.name}(I)V view-once setter on FMessage classes implementing ${iface.type}")
    }
}
