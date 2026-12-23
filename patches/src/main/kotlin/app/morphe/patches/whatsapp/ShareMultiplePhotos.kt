/* Flyboy Patches, 2026. SPDX-License-Identifier: GPL-3.0-only */
package app.morphe.patches.whatsapp

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.string
import app.morphe.patcher.util.addMethod
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.iface.reference.TypeReference

private const val SHARE = "Lapp/morphe/extension/whatsapp/SharePhotos;"
private const val BRIDGE = "Lapp/morphe/extension/whatsapp/SharePhotos\$Bridge;"
private const val PROVIDER = "Lcom/whatsapp/media/contentprovider/MediaProvider;"
private const val COLLECTION = "Ljava/util/Collection;"
private const val ACTIVITY = "Landroid/app/Activity;"
private const val URI = "Landroid/net/Uri;"
private const val FILE = "Ljava/io/File;"
private const val CANCEL_MEDIA_WA_TYPE_ANCHOR = "CancelTransferSelectionAction/execute mediaDataV2 is null media_wa_type:"
private const val SHARE_ACTION_ID = 6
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
        apkFileType = ApkFileType.APKM,
        appIconColor = 0x25D366,
        signatures = setOf(
            // WhatsApp LLC v3.1 rotated signer (Android 13+).
            "fb920d381bee1b2093f27dc8f13d994da629dc91887d0529b35c9a2dc4f4a6c2",
            // WhatsApp Inc. v3.0 signer (Android 7 to 12L).
            "3987d043d10aefaf5a8710b3671418fe57e0e19b653c9df82558feb5ffce5d44",
        ),
        targets = listOf(AppTarget(version = "2.26.49.97", minSdk = 26)),
    ))
    extendWith("extensions/whatsapp.mpe")

    execute {
        fun fail(message: String): Nothing = throw PatchException("$PATCH: $message")
        fun Method.insns() = implementation?.instructions?.toList().orEmpty()
        fun MethodReference.sig() = "$definingClass->$name(${parameterTypes.joinToString("")})$returnType"
        fun FieldReference.sig() = "$definingClass->$name:$type"
        fun ClassDef.requirePublicInstanceField(name: String, type: String) {
            val f = fields.singleOrNull { it.name == name && it.type == type }
                ?: fail("Expected field ${this.type}->$name:$type not found")
            if (!AccessFlags.PUBLIC.isSet(f.accessFlags) || AccessFlags.STATIC.isSet(f.accessFlags)) {
                fail("Expected public instance field ${this.type}->$name:$type")
            }
        }
        fun requireMethod(owner: String, name: String, result: String, vararg parameters: String): Method =
            classDefByOrNull(owner)?.methods?.singleOrNull {
                it.name == name && it.returnType == result &&
                    it.parameterTypes.map(CharSequence::toString) == parameters.toList()
            } ?: fail("Expected method $owner->$name not found or ambiguous")

        // 1. Resolve sharing entry point and message/media types from stable log anchor.
        val userActionShare = UserActionShareFingerprint.originalMethod
        val sharingType = userActionShare.definingClass
        val userShareParams = userActionShare.parameterTypes.map(CharSequence::toString)
        if (userShareParams.size != 3 || userShareParams[0] != ACTIVITY) {
            fail("Unexpected userActionShare signature: ${userActionShare.definingClass}->${userActionShare.name}$userShareParams")
        }
        val messageType = userShareParams[1]
        val launcherType = userShareParams[2]
        val mediaType = userActionShare.insns()
            .filter { it.opcode == Opcode.INSTANCE_OF }
            .mapNotNull { ((it as? ReferenceInstruction)?.reference as? TypeReference)?.type }
            .distinct().singleOrNull() ?: fail("Could not resolve media message class from userActionShare")

        // 2. Resolve MediaProvider URI builder and media data/file getters from unobfuscated MediaProvider.
        val providerClass = classDefByOrNull(PROVIDER) ?: fail("$PROVIDER not found")
        val buildUri = providerClass.methods.singleOrNull {
            AccessFlags.STATIC.isSet(it.accessFlags) && it.returnType == URI && it.parameterTypes.size == 3
        } ?: fail("Could not resolve unique static 3-arg $PROVIDER URI builder")
        val buildUriParams = buildUri.parameterTypes.map(CharSequence::toString)
        val ctxType = buildUriParams[0]
        val mediaInterfaceType = buildUriParams[1]
        val fw7Type = buildUriParams[2]
        val mediaDataGetter = buildUri.insns()
            .mapNotNull { (it as? ReferenceInstruction)?.reference as? MethodReference }
            .filter { it.definingClass == mediaInterfaceType && it.parameterTypes.isEmpty() }
            .distinctBy { it.sig() }.singleOrNull()
            ?: fail("Could not resolve media-data getter called by ${buildUri.definingClass}->${buildUri.name}")
        val mediaDataType = mediaDataGetter.returnType
        val mediaFileMethod = classDefByOrNull(mediaDataType)?.methods?.singleOrNull {
            !AccessFlags.STATIC.isSet(it.accessFlags) && it.parameterTypes.isEmpty() && it.returnType == FILE
        } ?: fail("Could not resolve unique ()Ljava/io/File; method on $mediaDataType")
        requireMethod(mediaType, mediaDataGetter.name, mediaDataType)

        // 3. Resolve prepareShare helper (static, called by userActionShare) and lazy/context helpers.
        val prepareShareRef = userActionShare.insns()
            .mapNotNull { (it as? ReferenceInstruction)?.reference as? MethodReference }
            .singleOrNull {
                it.definingClass == sharingType &&
                    it.returnType == "V" &&
                    it.parameterTypes.map(CharSequence::toString) == listOf(ACTIVITY, mediaInterfaceType, launcherType, sharingType)
            } ?: fail("Could not resolve prepareShare helper called from userActionShare")
        val prepareShare = classDefByOrNull(sharingType)?.methods?.singleOrNull {
            it.name == prepareShareRef.name &&
                it.returnType == prepareShareRef.returnType &&
                it.parameterTypes.map(CharSequence::toString) == prepareShareRef.parameterTypes.map(CharSequence::toString)
        } ?: fail("Could not resolve prepareShare implementation")
        val prepareInsns = prepareShare.insns()

        var sharingFw7Field: FieldReference? = null
        var lazyGetRef: MethodReference? = null
        var lazyWrapperType: String? = null
        var lazyProviderType: String? = null
        for (i in 0 until prepareInsns.size - 3) {
            val a = prepareInsns[i]
            val b = prepareInsns[i + 1]
            val mr = prepareInsns[i + 2]
            val c = prepareInsns[i + 3]
            if (a.opcode != Opcode.IGET_OBJECT || mr.opcode != Opcode.MOVE_RESULT_OBJECT || c.opcode != Opcode.CHECK_CAST) continue
            val f = (a as? ReferenceInstruction)?.reference as? FieldReference ?: continue
            val m = (b as? ReferenceInstruction)?.reference as? MethodReference ?: continue
            val t = (c as? ReferenceInstruction)?.reference as? TypeReference ?: continue
            if (f.definingClass == sharingType && t.type == fw7Type &&
                b.opcode == Opcode.INVOKE_STATIC && m.parameterTypes.size == 1 && m.returnType == "Ljava/lang/Object;"
            ) {
                sharingFw7Field = f
                lazyGetRef = m
                lazyWrapperType = f.type
                lazyProviderType = m.parameterTypes[0].toString()
            }
        }
        val fw7Field = sharingFw7Field ?: fail("Could not resolve fw7 lazy field in prepareShare")
        val lazyGet = lazyGetRef ?: fail("Could not resolve lazy getter in prepareShare")
        val wrapperType = lazyWrapperType ?: fail("Could not resolve lazy wrapper type")
        val providerType = lazyProviderType ?: fail("Could not resolve lazy provider type")

        var sharingCtxField: FieldReference? = null
        var getWorkRef: MethodReference? = null
        var getCtxRef: MethodReference? = null
        val ctxConverter = prepareInsns
            .mapNotNull { (it as? ReferenceInstruction)?.reference as? MethodReference }
            .distinctBy { it.sig() }
            .singleOrNull {
                it.parameterTypes.size == 1 && it.returnType == ctxType && it.definingClass != PROVIDER
            } ?: fail("Could not resolve context converter returning $ctxType in prepareShare")
        getCtxRef = ctxConverter
        val workType = ctxConverter.parameterTypes[0].toString()
        for (i in 0 until prepareInsns.size - 1) {
            val a = prepareInsns[i]
            val b = prepareInsns[i + 1]
            if (a.opcode != Opcode.IGET_OBJECT || b.opcode != Opcode.INVOKE_STATIC) continue
            val f = (a as? ReferenceInstruction)?.reference as? FieldReference ?: continue
            val m = (b as? ReferenceInstruction)?.reference as? MethodReference ?: continue
            if (f.definingClass == sharingType && f.type == wrapperType &&
                m.parameterTypes.map(CharSequence::toString) == listOf(providerType) && m.returnType == workType
            ) {
                sharingCtxField = f
                getWorkRef = m
            }
        }
        val ctxField = sharingCtxField ?: fail("Could not resolve context lazy field in prepareShare")
        val getWork = getWorkRef ?: fail("Could not resolve work-holder getter returning $workType")
        val getCtx = getCtxRef

        // 4. Find the action dispatcher (I, Collection)Z calling userActionShare.
        val userShareSig = "$sharingType->${userActionShare.name}($ACTIVITY$messageType$launcherType)V"
        val dispatchMatches = mutableListOf<Pair<ClassDef, Method>>()
        classDefForEach { c ->
            c.methods.forEach { m ->
                if (m.returnType == "Z" &&
                    m.parameterTypes.map(CharSequence::toString) == listOf("I", COLLECTION) &&
                    m.insns().any {
                        val ref = (it as? ReferenceInstruction)?.reference as? MethodReference
                        ref != null && ref.sig() == userShareSig
                    }
                ) {
                    dispatchMatches += c to m
                }
            }
        }
        val (dispatchClassDef, dispatchMethodDef) = dispatchMatches.singleOrNull()
            ?: fail("Expected single (I, Collection)Z dispatcher calling $userShareSig, found ${dispatchMatches.size}")
        val dispatchType = dispatchClassDef.type
        val dispatchInsns = dispatchMethodDef.insns()

        // Resolve message.media_wa_type field right before the CancelTransferSelectionAction log string.
        val cancelIdx = dispatchInsns.indexOfFirst {
            ((it as? ReferenceInstruction)?.reference as? StringReference)?.string == CANCEL_MEDIA_WA_TYPE_ANCHOR
        }
        if (cancelIdx < 0) fail("Could not find '$CANCEL_MEDIA_WA_TYPE_ANCHOR' in dispatcher")
        val mediaWaTypeField = dispatchInsns.take(cancelIdx).asReversed()
            .filter { it.opcode == Opcode.IGET }
            .mapNotNull { (it as? ReferenceInstruction)?.reference as? FieldReference }
            .firstOrNull { it.definingClass == messageType && it.type == "I" }
            ?: fail("Could not resolve media_wa_type int field on $messageType")

        // 5. Resolve ordinary Share action (id 6) and its SingleAction base class from dispatcher case 6.
        val userShareCallIdx = dispatchInsns.indexOfFirst {
            val ref = (it as? ReferenceInstruction)?.reference as? MethodReference
            ref != null && ref.sig() == userShareSig
        }
        if (userShareCallIdx < 0) fail("userActionShare call vanished in dispatcher")
        var actionSharingField: FieldReference? = null
        for (i in userShareCallIdx - 1 downTo 3) {
            val a = dispatchInsns[i - 3]
            val b = dispatchInsns[i - 2]
            val mr = dispatchInsns[i - 1]
            val c = dispatchInsns[i]
            if (a.opcode != Opcode.IGET_OBJECT || b.opcode != Opcode.INVOKE_STATIC ||
                mr.opcode != Opcode.MOVE_RESULT_OBJECT || c.opcode != Opcode.CHECK_CAST
            ) continue
            val f = (a as? ReferenceInstruction)?.reference as? FieldReference ?: continue
            val m = (b as? ReferenceInstruction)?.reference as? MethodReference ?: continue
            val t = (c as? ReferenceInstruction)?.reference as? TypeReference ?: continue
            if (f.type == wrapperType && m.sig() == lazyGet.sig() && t.type == sharingType) {
                actionSharingField = f
                break
            }
        }
        val sharingField = actionSharingField ?: fail("Could not resolve share action's sharing lazy field")
        val actionType = sharingField.definingClass
        val actionClassDef = classDefByOrNull(actionType) ?: fail("Share action class $actionType not found")
        val baseActionType = actionClassDef.superclass ?: fail("$actionType has no superclass")
        val baseActionDef = classDefByOrNull(baseActionType) ?: fail("Base action class $baseActionType not found")
        if (BRIDGE in actionClassDef.interfaces) fail("Share action already implements Bridge")

        val getIdMethod = requireMethod(actionType, "getId", "I")
        val idLiteral = getIdMethod.insns().firstOrNull() as? NarrowLiteralInstruction
        if (idLiteral?.narrowLiteral != SHARE_ACTION_ID) fail("Share action ID is not $SHARE_ACTION_ID")

        // Confirm no sibling subclass of baseActionType shares ID 6.
        val siblingIds = mutableListOf<String>()
        classDefForEach { c ->
            if (c.superclass == baseActionType) {
                val idM = c.methods.singleOrNull { it.name == "getId" && it.returnType == "I" && it.parameterTypes.isEmpty() }
                val lit = idM?.insns()?.firstOrNull() as? NarrowLiteralInstruction
                if (lit?.narrowLiteral == SHARE_ACTION_ID) siblingIds += c.type
            }
        }
        if (siblingIds != listOf(actionType)) {
            fail("Expected $actionType to be the only $baseActionType subclass with ID $SHARE_ACTION_ID, found $siblingIds")
        }

        // Resolve repo lazy field, repo class, repo action field, provider get(), and activity field from case 6.
        var dispatchRepoField: FieldReference? = null
        var repoType: String? = null
        var repoActionField: FieldReference? = null
        var repoGetRef: MethodReference? = null
        for (i in userShareCallIdx - 1 downTo 7) {
            val f0 = dispatchInsns[i - 7]
            val m0 = dispatchInsns[i - 6]
            val mr0 = dispatchInsns[i - 5]
            val c0 = dispatchInsns[i - 4]
            val f1 = dispatchInsns[i - 3]
            val m1 = dispatchInsns[i - 2]
            val mr1 = dispatchInsns[i - 1]
            val c1 = dispatchInsns[i]
            if (f0.opcode != Opcode.IGET_OBJECT || m0.opcode != Opcode.INVOKE_STATIC ||
                mr0.opcode != Opcode.MOVE_RESULT_OBJECT || c0.opcode != Opcode.CHECK_CAST ||
                f1.opcode != Opcode.IGET_OBJECT || m1.opcode != Opcode.INVOKE_INTERFACE ||
                mr1.opcode != Opcode.MOVE_RESULT_OBJECT || c1.opcode != Opcode.CHECK_CAST
            ) continue
            val repoLazy = (f0 as? ReferenceInstruction)?.reference as? FieldReference ?: continue
            val lazyCall = (m0 as? ReferenceInstruction)?.reference as? MethodReference ?: continue
            val repoCast = (c0 as? ReferenceInstruction)?.reference as? TypeReference ?: continue
            val repoField = (f1 as? ReferenceInstruction)?.reference as? FieldReference ?: continue
            val getCall = (m1 as? ReferenceInstruction)?.reference as? MethodReference ?: continue
            val actionCast = (c1 as? ReferenceInstruction)?.reference as? TypeReference ?: continue
            if (repoLazy.definingClass == dispatchType && repoLazy.type == wrapperType &&
                lazyCall.sig() == lazyGet.sig() &&
                repoField.definingClass == repoCast.type && repoField.type == providerType &&
                getCall.definingClass == providerType && getCall.parameterTypes.isEmpty() &&
                getCall.returnType == "Ljava/lang/Object;" && actionCast.type == actionType
            ) {
                dispatchRepoField = repoLazy
                repoType = repoCast.type
                repoActionField = repoField
                repoGetRef = getCall
                break
            }
        }
        val repoLazyField = dispatchRepoField ?: fail("Could not resolve dispatcher's repository lazy field")
        val resolvedRepoType = repoType ?: fail("Could not resolve action repository class")
        val resolvedRepoActionField = repoActionField ?: fail("Could not resolve repository's share action field")
        val repoGet = repoGetRef ?: fail("Could not resolve lazy provider get() method")

        val dispatchActivityField = dispatchInsns.slice(0 until userShareCallIdx).asReversed()
            .filter { it.opcode == Opcode.IGET_OBJECT }
            .mapNotNull { (it as? ReferenceInstruction)?.reference as? FieldReference }
            .firstOrNull { f ->
                f.definingClass == dispatchType && extendsClass(f.type, ACTIVITY)
            } ?: fail("Could not resolve dispatcher Activity field")

        // 6. Validate action eligibility method and base collection gates without hardcoding obfuscated names.
        val abstractEligibility = baseActionDef.methods.singleOrNull {
            AccessFlags.ABSTRACT.isSet(it.accessFlags) &&
                it.returnType == "Z" &&
                it.parameterTypes.map(CharSequence::toString) == listOf(messageType)
        } ?: fail("Could not resolve single abstract ($messageType)Z eligibility method on $baseActionType")
        requireMethod(actionType, abstractEligibility.name, "Z", messageType)

        val gateMethods = baseActionDef.methods.filter { m ->
            AccessFlags.FINAL.isSet(m.accessFlags) &&
                m.returnType == "Z" &&
                m.parameterTypes.map(CharSequence::toString) == listOf(COLLECTION) &&
                m.insns().any {
                    ((it as? ReferenceInstruction)?.reference as? MethodReference)?.sig() == "$COLLECTION->size()I"
                } &&
                m.insns().any {
                    val ref = (it as? ReferenceInstruction)?.reference as? MethodReference
                    ref != null && ref.definingClass == baseActionType &&
                        ref.returnType == "Z" &&
                        ref.parameterTypes.map(CharSequence::toString) == listOf(messageType)
                }
        }
        if (gateMethods.size != 2) {
            fail("Expected 2 final ($COLLECTION)Z single-item gates on $baseActionType, found ${gateMethods.size}")
        }

        // Validate public instance field access before emitting bytecode.
        actionClassDef.requirePublicInstanceField(sharingField.name, sharingField.type)
        dispatchClassDef.requirePublicInstanceField(repoLazyField.name, repoLazyField.type)
        dispatchClassDef.requirePublicInstanceField(dispatchActivityField.name, dispatchActivityField.type)
        classDefByOrNull(resolvedRepoType)?.requirePublicInstanceField(resolvedRepoActionField.name, resolvedRepoActionField.type)
            ?: fail("Repository class $resolvedRepoType not found")
        classDefByOrNull(sharingType)?.apply {
            requirePublicInstanceField(ctxField.name, ctxField.type)
            requirePublicInstanceField(fw7Field.name, fw7Field.type)
        } ?: fail("Sharing class $sharingType not found")
        classDefByOrNull(messageType)?.requirePublicInstanceField(mediaWaTypeField.name, mediaWaTypeField.type)
            ?: fail("Message class $messageType not found")

        val action = mutableClassDefBy(actionType)
        val baseAction = mutableClassDefBy(baseActionType)
        val gates = gateMethods.map { gm ->
            baseAction.methods.single {
                it.name == gm.name && it.returnType == gm.returnType &&
                    it.parameterTypes.map(CharSequence::toString) == listOf(COLLECTION)
            }.also { it.requireWaLocals(PATCH, 3) }
        }
        val dispatch = mutableClassDefBy(dispatchType).methods.single {
            it.name == dispatchMethodDef.name && it.returnType == "Z" &&
                it.parameterTypes.map(CharSequence::toString) == listOf("I", COLLECTION)
        }.also { it.requireWaLocals(PATCH, 1) }

        // 7. Emit bridge methods, base collection gate branches, and dispatcher hook.
        action.interfaces.add(BRIDGE)
        action.addMethod(
            name = "flyboyCanSharePhoto", returnType = "Z",
            accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
            parameters = listOf("Ljava/lang/Object;"),
            smali = """
                instance-of v0, p1, $mediaType
                if-eqz v0, :no
                check-cast p1, $messageType
                iget v0, p1, ${mediaWaTypeField.sig()}
                const/4 v1, 0x1
                if-ne v0, v1, :no
                invoke-virtual { p0, p1 }, $actionType->${abstractEligibility.name}($messageType)Z
                move-result v0
                return v0
                :no
                const/4 v0, 0x0
                return v0
            """,
        )
        action.addMethod(
            name = "flyboyPhotoUri", returnType = URI,
            accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
            parameters = listOf("Ljava/lang/Object;"),
            smali = """
                move-object v3, p1
                check-cast v3, $mediaType
                invoke-virtual { v3 }, $mediaType->${mediaDataGetter.name}()$mediaDataType
                move-result-object v1
                if-eqz v1, :missing
                invoke-virtual { v1 }, $mediaDataType->${mediaFileMethod.name}()$FILE
                move-result-object v1
                if-eqz v1, :missing
                invoke-virtual { v1 }, $FILE->exists()Z
                move-result v0
                if-eqz v0, :missing
                iget-object v0, p0, ${sharingField.sig()}
                invoke-static { v0 }, ${lazyGet.sig()}
                move-result-object v0
                check-cast v0, $sharingType
                iget-object v1, v0, ${ctxField.sig()}
                invoke-static { v1 }, ${getWork.sig()}
                move-result-object v1
                invoke-static { v1 }, ${getCtx.sig()}
                move-result-object v1
                iget-object v2, v0, ${fw7Field.sig()}
                invoke-static { v2 }, ${lazyGet.sig()}
                move-result-object v2
                check-cast v2, $fw7Type
                invoke-static { v1, v3, v2 }, ${buildUri.definingClass}->${buildUri.name}($ctxType$mediaInterfaceType$fw7Type)$URI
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
                instance-of v1, v0, $actionType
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

        mutableClassDefBy(dispatchType).addMethod(
            name = "flyboyShareMultiple", returnType = "Z",
            accessFlags = listOf(AccessFlags.PRIVATE, AccessFlags.FINAL),
            parameters = listOf("I", COLLECTION),
            smali = """
                const/4 v0, 0x6
                if-ne p1, v0, :stock
                if-eqz p2, :stock
                invoke-interface { p2 }, $COLLECTION->size()I
                move-result v0
                const/4 v1, 0x1
                if-le v0, v1, :stock
                iget-object v2, p0, ${repoLazyField.sig()}
                invoke-static { v2 }, ${lazyGet.sig()}
                move-result-object v2
                check-cast v2, $resolvedRepoType
                iget-object v2, v2, ${resolvedRepoActionField.sig()}
                invoke-interface { v2 }, ${repoGet.sig()}
                move-result-object v2
                check-cast v2, $BRIDGE
                iget-object v0, p0, ${dispatchActivityField.sig()}
                move-object v1, p2
                invoke-static { v0, v1, v2 }, $SHARE->share($ACTIVITY$COLLECTION$BRIDGE)V
                const/4 v0, 0x1
                return v0
                :stock
                const/4 v0, 0x0
                return v0
            """,
        )
        dispatch.addInstructionsWithLabels(0, """
            invoke-direct/range { p0 .. p2 }, $dispatchType->flyboyShareMultiple(I$COLLECTION)Z
            move-result v0
            if-eqz v0, :stock
            return v0
        """, ExternalLabel("stock", dispatch.getInstruction(0)))
    }
}
