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
import com.android.tools.smali.dexlib2.iface.reference.StringReference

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
        fun isMessageKey(type: String): Boolean {
            val c = classDefByOrNull(type) ?: return false
            val instanceFields = c.fields.filter { !AccessFlags.STATIC.isSet(it.accessFlags) }
            if (instanceFields.size != 3 || instanceFields.count { it.type == "Z" } != 1) return false
            val toString = c.methods.firstOrNull { it.name == "toString" && it.parameterTypes.isEmpty() }
                ?: return false
            return toString.implementation?.instructions?.any { insn ->
                ((insn as? ReferenceInstruction)?.reference as? StringReference)?.string?.contains("Key") == true
            } == true
        }
        val keyField = fMessage.fields
            .filter { !AccessFlags.STATIC.isSet(it.accessFlags) && isMessageKey(it.type) }
            .lastOrNull() ?: fail("no message key field in ${fMessage.type}")
        if (AccessFlags.PRIVATE.isSet(keyField.accessFlags)) fail("key field ${keyField.name} is private")
        val keyClass = classDefByOrNull(keyField.type)!!
        val fromMe = keyClass.fields.single { !AccessFlags.STATIC.isSet(it.accessFlags) && it.type == "Z" }
        if (AccessFlags.PRIVATE.isSet(fromMe.accessFlags)) fail("fromMe field ${fromMe.name} is private")
        val keyRef = "${fMessage.type}->${keyField.name}:${keyField.type}"
        val fromMeRef = "${keyClass.type}->${fromMe.name}:Z"

        // The two-method interface called from the INSERT_VIEW_ONCE_SQL method.
        val sql = InsertViewOnceFingerprint.method
        val iface = sql.implementation!!.instructions.asSequence()
            .mapNotNull { (it as? ReferenceInstruction)?.reference as? MethodReference }
            .mapNotNull { classDefByOrNull(it.definingClass) }
            .firstOrNull { AccessFlags.INTERFACE.isSet(it.accessFlags) && it.methods.count() == 2 }
            ?: fail("no two-method interface called from ${sql.definingClass}->${sql.name}")

        fun extendsFMessage(c: ClassDef): Boolean {
            var type: String? = c.type
            val seen = mutableSetOf<String>()
            while (type != null && seen.add(type)) {
                if (type == fMessage.type) return true
                type = classDefByOrNull(type)?.superclass
            }
            return false
        }

        val implementors = mutableListOf<ClassDef>()
        classDefForEach { c -> if (iface.type in c.interfaces.map { it.toString() }) implementors += c }
        if (implementors.isEmpty()) fail("nothing implements ${iface.type}")

        var patched = 0
        for (impl in implementors) {
            if (!extendsFMessage(impl)) continue
            val mutable = mutableClassDefBy(impl)
            for (method in mutable.methods) {
                if (method.returnType != "V" || method.parameterTypes.map { it.toString() } != listOf("I")) continue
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
        if (patched == 0) fail("no (I)V view-once setter on FMessage classes implementing ${iface.type}")
    }
}
