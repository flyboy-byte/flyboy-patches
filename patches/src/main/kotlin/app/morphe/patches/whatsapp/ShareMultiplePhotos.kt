/* Flyboy Patches, 2026. SPDX-License-Identifier: GPL-3.0-only */
package app.morphe.patches.whatsapp

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.string
import app.morphe.patcher.util.addMethod
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction

private const val SHARE = "Lapp/morphe/extension/whatsapp/SharePhotos;"
private const val BRIDGE = "Lapp/morphe/extension/whatsapp/SharePhotos\$Bridge;"
private const val ACTION = "LX/5vn;"
private const val DISPATCH = "LX/606;"
private const val SHARING = "LX/8tE;"
private const val MESSAGE = "LX/17N;"
private const val MEDIA = "LX/1zM;"
private const val PROVIDER = "Lcom/whatsapp/media/contentprovider/MediaProvider;"
private const val COLLECTION = "Ljava/util/Collection;"
private const val PATCH = "Share multiple photos"

private object UserActionShareFingerprint : Fingerprint(
    returnType = "V",
    filters = listOf(string("UserActionsSharing/userActionShare/app/share/message-is-not-media-message")),
)

/** Separate target list: the older WhatsApp patches have not been validated on this APK. */
@Suppress("unused")
val shareMultiplePhotosPatch = bytecodePatch(
    name = PATCH,
    description = "Share several downloaded, ordinary photos through Android's share sheet. " +
        "Keeps WhatsApp's per-photo restrictions. Experimental; use a test number.",
    default = false,
) {
    compatibleWith(Compatibility(
        name = "WhatsApp",
        packageName = "com.whatsapp",
        targets = listOf(AppTarget(version = "2.26.49.97", isExperimental = true)),
        appIconColor = 0x25D366,
    ))
    extendWith("extensions/whatsapp.mpe")

    execute {
        fun fail(message: String): Nothing = throw PatchException("$PATCH: $message")
        fun method(owner: String, name: String, result: String, vararg parameters: String): Method =
            classDefByOrNull(owner)?.methods?.singleOrNull {
                it.name == name && it.returnType == result &&
                    it.parameterTypes.map(CharSequence::toString) == parameters.toList()
            } ?: fail("Expected method $owner->$name not found or ambiguous")
        fun mutableMethod(owner: String, name: String, result: String, vararg parameters: String): MutableMethod {
            method(owner, name, result, *parameters)
            return mutableClassDefBy(owner).methods.single {
                it.name == name && it.returnType == result &&
                    it.parameterTypes.map(CharSequence::toString) == parameters.toList()
            }
        }
        fun field(owner: String, name: String, type: String) {
            val f = classDefByOrNull(owner)?.fields?.singleOrNull { it.name == name && it.type == type }
                ?: fail("Expected field $owner->$name:$type not found")
            if (!AccessFlags.PUBLIC.isSet(f.accessFlags) || AccessFlags.STATIC.isSet(f.accessFlags)) {
                fail("Expected public instance field $owner->$name")
            }
        }
        fun requireReferences(m: Method, vararg references: String) {
            val found = m.implementation?.instructions?.toList().orEmpty().mapNotNull {
                (it as? ReferenceInstruction)?.reference?.toString()
            }.toSet()
            references.forEach { if (it !in found) fail("${m.definingClass}->${m.name} no longer uses $it") }
        }

        // This first implementation deliberately pins the inspected APK's identifiers. The log
        // anchor and all bridge boundaries must match before any app bytecode is changed.
        if (UserActionShareFingerprint.originalMethod.definingClass != SHARING) fail("Sharing class changed")
        val action = mutableClassDefBy(ACTION)
        if (action.superclass != "LX/7FW;" || BRIDGE in action.interfaces) fail("Unexpected share action hierarchy")
        val stockEligibility = method(ACTION, "A03", "Z", MESSAGE)
        requireReferences(stockEligibility, "LX/7dQ;->BY4($MESSAGE)Z")
        val getId = method(ACTION, "getId", "I")
        val idLiteral = getId.implementation?.instructions?.firstOrNull()
            as? com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction
        if (idLiteral?.narrowLiteral != 6) fail("Ordinary share action ID changed")
        val gates = listOf("Cx3", "CxZ").map { mutableMethod("LX/7FW;", it, "Z", COLLECTION) }
        gates.forEachIndexed { index, gate ->
            gate.requireWaLocals(PATCH, 3)
            requireReferences(gate, "$COLLECTION->size()I", "LX/7FW;->${if (index == 0) "A03" else "A02"}($MESSAGE)Z")
        }
        val dispatch = mutableMethod(DISPATCH, "AVH", "Z", "I", COLLECTION)
        dispatch.requireWaLocals(PATCH, 1)
        requireReferences(dispatch,
            "$SHARING->A0A(Landroid/app/Activity;${MESSAGE}LX/0KR;)V",
            "LX/5vb;->A0F:LX/00T;", "$DISPATCH->A02:LX/0IU;",
        )
        listOf(
            Triple(ACTION, "A02", "LX/042;"), Triple(DISPATCH, "A00", "LX/042;"),
            Triple(DISPATCH, "A02", "LX/0IU;"), Triple("LX/5vb;", "A0F", "LX/00T;"),
            Triple(SHARING, "A0C", "LX/042;"), Triple(SHARING, "A0A", "LX/042;"),
            Triple(MESSAGE, "A0i", "I"), Triple(MEDIA, "A01", "LX/Ehe;"),
        ).forEach { (owner, name, type) -> field(owner, name, type) }
        method(PROVIDER, "A03", "Landroid/net/Uri;", "LX/09v;", "LX/1zL;", "LX/Fw7;")
        method("LX/Ehe;", "A09", "Ljava/io/File;")
        method("LX/2Gp;", "A05", "LX/07d;", "LX/00T;")
        method("LX/2Gp;", "A0G", "LX/09v;", "LX/07d;")

        action.interfaces.add(BRIDGE)
        action.addMethod(
            name = "flyboyCanSharePhoto", returnType = "Z",
            accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
            parameters = listOf("Ljava/lang/Object;"),
            smali = """
                instance-of v0, p1, $MEDIA
                if-eqz v0, :no
                check-cast p1, $MESSAGE
                iget v0, p1, $MESSAGE->A0i:I
                const/4 v1, 0x1
                if-ne v0, v1, :no
                invoke-virtual { p0, p1 }, $ACTION->A03($MESSAGE)Z
                move-result v0
                return v0
                :no
                const/4 v0, 0x0
                return v0
            """,
        )
        action.addMethod(
            name = "flyboyPhotoUri", returnType = "Landroid/net/Uri;",
            accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
            parameters = listOf("Ljava/lang/Object;"),
            smali = """
                move-object v3, p1
                check-cast v3, $MEDIA
                iget-object v1, v3, $MEDIA->A01:LX/Ehe;
                if-eqz v1, :missing
                invoke-virtual { v1 }, LX/Ehe;->A09()Ljava/io/File;
                move-result-object v1
                if-eqz v1, :missing
                invoke-virtual { v1 }, Ljava/io/File;->exists()Z
                move-result v0
                if-eqz v0, :missing
                iget-object v0, p0, $ACTION->A02:LX/042;
                invoke-static { v0 }, LX/00D;->A06(LX/00T;)Ljava/lang/Object;
                move-result-object v0
                check-cast v0, $SHARING
                iget-object v1, v0, $SHARING->A0C:LX/042;
                invoke-static { v1 }, LX/2Gp;->A05(LX/00T;)LX/07d;
                move-result-object v1
                invoke-static { v1 }, LX/2Gp;->A0G(LX/07d;)LX/09v;
                move-result-object v1
                iget-object v2, v0, $SHARING->A0A:LX/042;
                invoke-static { v2 }, LX/00D;->A06(LX/00T;)Ljava/lang/Object;
                move-result-object v2
                check-cast v2, LX/Fw7;
                invoke-static { v1, v3, v2 }, $PROVIDER->A03(LX/09v;LX/1zL;LX/Fw7;)Landroid/net/Uri;
                move-result-object v0
                return-object v0
                :missing
                const/4 v0, 0x0
                return-object v0
            """,
        )

        // Only the ordinary share action takes this branch, and only for a multi-selection.
        // Other actions, empty selections and single-photo sharing retain their original code.
        gates.forEach { gate ->
            gate.addInstructionsWithLabels(0, """
                move-object/from16 v0, p0
                instance-of v1, v0, $ACTION
                if-eqz v1, :stock
                invoke-interface/range { p1 .. p1 }, $COLLECTION->size()I
                move-result v1
                const/4 v2, 0x1
                if-le v1, v2, :stock
                check-cast v0, $BRIDGE
                move-object/from16 v1, p1
                invoke-static/range { v0 .. v1 }, $SHARE->canShare($BRIDGE$COLLECTION)Z
                move-result v0
                return v0
            """, ExternalLabel("stock", gate.getInstruction(0)))
        }

        mutableClassDefBy(DISPATCH).addMethod(
            name = "flyboyShareMultiple", returnType = "Z",
            accessFlags = listOf(AccessFlags.PRIVATE, AccessFlags.FINAL),
            parameters = listOf("I", COLLECTION),
            smali = """
                const/4 v0, 0x6
                if-ne p1, v0, :stock
                invoke-interface { p2 }, $COLLECTION->size()I
                move-result v0
                const/4 v1, 0x1
                if-le v0, v1, :stock
                iget-object v2, p0, $DISPATCH->A00:LX/042;
                invoke-static { v2 }, LX/00D;->A06(LX/00T;)Ljava/lang/Object;
                move-result-object v2
                check-cast v2, LX/5vb;
                iget-object v2, v2, LX/5vb;->A0F:LX/00T;
                invoke-interface { v2 }, LX/00T;->get()Ljava/lang/Object;
                move-result-object v2
                check-cast v2, $BRIDGE
                iget-object v0, p0, $DISPATCH->A02:LX/0IU;
                move-object v1, p2
                invoke-static { v0, v1, v2 }, $SHARE->share(Landroid/app/Activity;$COLLECTION$BRIDGE)V
                const/4 v0, 0x1
                return v0
                :stock
                const/4 v0, 0x0
                return v0
            """,
        )
        dispatch.addInstructionsWithLabels(0, """
            invoke-direct/range { p0 .. p2 }, $DISPATCH->flyboyShareMultiple(I$COLLECTION)Z
            move-result v0
            if-eqz v0, :stock
            return v0
        """, ExternalLabel("stock", dispatch.getInstruction(0)))
    }
}
