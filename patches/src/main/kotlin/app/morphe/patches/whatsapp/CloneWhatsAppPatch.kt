/* Flyboy Patches, 2026. SPDX-License-Identifier: GPL-3.0-only */
package app.morphe.patches.whatsapp

import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.classDefByOrNull
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourceXml
import app.morphe.patcher.patch.stringOption
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction31c
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableStringReference
import java.util.logging.Logger

private const val ORIGINAL_PKG = "com.whatsapp"
private const val CLONE_PATCH_NAME = "Clone WhatsApp"

private val SELF_TARGET_METHODS = setOf(
    "Landroid/content/Intent;->setClassName(Ljava/lang/String;Ljava/lang/String;)Landroid/content/Intent;",
    "Landroid/content/Intent;->setPackage(Ljava/lang/String;)Landroid/content/Intent;",
    "Landroid/content/ComponentName;-><init>(Ljava/lang/String;Ljava/lang/String;)V",
    "Landroid/view/accessibility/AccessibilityNodeInfo;->setPackageName(Ljava/lang/CharSequence;)V",
)

private val COMPONENT_TAGS = listOf("activity", "activity-alias", "service", "receiver", "provider")
private val PERMISSION_ATTRS = listOf("android:permission", "android:readPermission", "android:writePermission")

/**
 * Side-by-side WhatsApp clone patch.
 *
 * Morphe's generic "Clone app" fails on WhatsApp because WhatsApp hardcodes "com.whatsapp" in
 * internal Intent.setClassName / ComponentName helpers (for example, EULA launching RegisterPhone
 * via a helper that discards context.getPackageName()).
 *
 * This patch renames the manifest package, custom permissions, and provider authorities, then
 * structurally rewrites only:
 * 1. Exact strings matching manifest-declared renamed permissions, provider authorities, and
 *    `content://<authority>` URI prefixes (never class names or registration extras).
 * 2. Exact `"com.whatsapp"` const-strings whose register flows into Intent.setClassName,
 *    Intent.setPackage, ComponentName.<init>, or AccessibilityNodeInfo.setPackageName.
 */
@Suppress("unused")
val cloneWhatsAppPatch = patch(
    name = CLONE_PATCH_NAME,
    description = "Installs patched WhatsApp alongside official WhatsApp (default: com.whatsapp.morphe). " +
        "Do NOT combine with generic Clone app. Experimental; use a spare number.",
    default = false,
) {
    val packageNameOption = stringOption(
        key = "packageName",
        default = "com.whatsapp.morphe",
        title = "Package name",
        description = "Package name for the cloned WhatsApp install.",
        required = true,
    )
    val appNameOption = stringOption(
        key = "appName",
        default = "WhatsApp Clone",
        title = "App name",
        description = "Launcher label for the cloned WhatsApp install (leave empty to keep original).",
        required = false,
    )

    compatibleWith(Compatibility(
        name = "WhatsApp",
        packageName = ORIGINAL_PKG,
        apkFileType = ApkFileType.APKM,
        appIconColor = 0x25D366,
        signatures = setOf(
            "fb920d381bee1b2093f27dc8f13d994da629dc91887d0529b35c9a2dc4f4a6c2",
            "3987d043d10aefaf5a8710b3671418fe57e0e19b653c9df82558feb5ffce5d44",
        ),
        targets = listOf(AppTarget(version = "2.26.49.97", minSdk = 26)),
    ))

    execute {
        val targetPkg = packageNameOption.value?.trim().orEmpty()
        if (targetPkg.isEmpty() || targetPkg == ORIGINAL_PKG || !targetPkg.contains('.')) {
            throw PatchException("$CLONE_PATCH_NAME: invalid target package name '$targetPkg'")
        }
        val appLabel = appNameOption.value?.trim().orEmpty()
        val log = Logger.getLogger("CloneWhatsApp")

        val renamedPermissions = linkedMapOf<String, String>()
        val renamedAuthorities = linkedMapOf<String, String>()

        // 1. Update AndroidManifest.xml and collect exact renamed permissions & authorities.
        resourceXml("AndroidManifest.xml").use { manifest ->
            manifest.root.setAttribute("package", targetPkg)

            if (appLabel.isNotEmpty()) {
                manifest.elements("application").firstOrNull()
                    ?.setAttribute("android:label", appLabel)
            }

            manifest.elements("permission").forEach { elem ->
                val oldName = elem.attribute("android:name").orEmpty()
                if (oldName.startsWith("$ORIGINAL_PKG.")) {
                    val newName = "$targetPkg." + oldName.removePrefix("$ORIGINAL_PKG.")
                    elem.setAttribute("android:name", newName)
                    renamedPermissions[oldName] = newName
                }
            }

            manifest.elements("uses-permission").forEach { elem ->
                val oldName = elem.attribute("android:name").orEmpty()
                renamedPermissions[oldName]?.let { elem.setAttribute("android:name", it) }
            }

            manifest.elements("provider").forEach { elem ->
                val raw = elem.attribute("android:authorities").orEmpty()
                if (raw.isEmpty()) return@forEach
                val updated = raw.split(';').filter { it.isNotEmpty() }.map { auth ->
                    val newAuth = when {
                        auth.startsWith("$ORIGINAL_PKG.") -> "$targetPkg." + auth.removePrefix("$ORIGINAL_PKG.")
                        auth.startsWith('@') -> auth
                        else -> "${targetPkg}_$auth"
                    }
                    if (newAuth != auth && !auth.startsWith('@')) {
                        renamedAuthorities[auth] = newAuth
                    }
                    newAuth
                }
                elem.setAttribute("android:authorities", updated.joinToString(";"))
            }

            for (tag in COMPONENT_TAGS) {
                manifest.elements(tag).forEach { elem ->
                    for (attr in PERMISSION_ATTRS) {
                        val oldPerm = elem.attribute(attr).orEmpty()
                        renamedPermissions[oldPerm]?.let { elem.setAttribute(attr, it) }
                    }
                }
            }
        }

        // Longest keys first for prefix replacement on content:// URIs.
        val sortedContentPrefixes = renamedAuthorities.entries
            .sortedByDescending { it.key.length }
            .map { "content://${it.key}" to "content://${it.value}" }

        fun rewriteExactOrContentUri(value: String): String? {
            renamedAuthorities[value]?.let { return it }
            renamedPermissions[value]?.let { return it }
            if (value.startsWith("content://")) {
                for ((oldPrefix, newPrefix) in sortedContentPrefixes) {
                    if (value == oldPrefix ||
                        value.startsWith("$oldPrefix/") ||
                        value.startsWith("$oldPrefix?")
                    ) {
                        return newPrefix + value.removePrefix(oldPrefix)
                    }
                }
            }
            return null
        }

        // 2. Locate WhatsApp's BuildConfig APPLICATION_ID getter via MediaProvider.<clinit>,
        // which calls it (SecurePendingIntent, MediaProvider, StickerProvider, etc. all read it).
        val mediaProviderClinit = classDefByOrNull("Lcom/whatsapp/media/contentprovider/MediaProvider;")
            ?.methods?.singleOrNull { it.name == "<clinit>" }
            ?: throw PatchException("$CLONE_PATCH_NAME: MediaProvider.<clinit> not found")
        val appIdGetterCandidates = mediaProviderClinit.implementation?.instructions?.toList().orEmpty()
            .mapNotNull { ins ->
                if (ins.opcode != Opcode.INVOKE_STATIC) return@mapNotNull null
                val ref = (ins as ReferenceInstruction).reference as? MethodReference ?: return@mapNotNull null
                if (ref.parameterTypes.isNotEmpty() || ref.returnType != "Ljava/lang/String;") return@mapNotNull null
                val m = classDefByOrNull(ref.definingClass)?.methods?.singleOrNull {
                    it.name == ref.name && it.parameterTypes.isEmpty() && it.returnType == "Ljava/lang/String;"
                } ?: return@mapNotNull null
                val hasWaConst = m.implementation?.instructions?.toList().orEmpty().any {
                    (it.opcode == Opcode.CONST_STRING || it.opcode == Opcode.CONST_STRING_JUMBO) &&
                        ((it as ReferenceInstruction).reference as? StringReference)?.string == ORIGINAL_PKG
                }
                if (hasWaConst) m else null
            }
            .distinctBy { "${it.definingClass}->${it.name}" }
        val appIdGetter = appIdGetterCandidates.singleOrNull()
            ?: throw PatchException(
                "$CLONE_PATCH_NAME: expected 1 APPLICATION_ID getter called by MediaProvider.<clinit>, " +
                    "found ${appIdGetterCandidates.size}",
            )

        // 3. Rewrite safe hardcoded strings in DEX without touching class names or extras.
        var appIdRewrites = 0
        var intentPkgRewrites = 0
        var providerPermRewrites = 0
        val pendingClassEdits = linkedMapOf<String, MutableList<Triple<String, Int, String>>>()

        // Rewrite "com.whatsapp" inside the APPLICATION_ID getter (e.g. LX/00X;->A00).
        appIdGetter.implementation!!.instructions.toList().forEachIndexed { idx, ins ->
            if ((ins.opcode == Opcode.CONST_STRING || ins.opcode == Opcode.CONST_STRING_JUMBO) &&
                ((ins as ReferenceInstruction).reference as? StringReference)?.string == ORIGINAL_PKG
            ) {
                val methodKey = "${appIdGetter.name}()Ljava/lang/String;"
                pendingClassEdits.getOrPut(appIdGetter.definingClass) { mutableListOf() }
                    .add(Triple(methodKey, idx, targetPkg))
                appIdRewrites++
            }
        }
        if (appIdRewrites == 0) {
            throw PatchException("$CLONE_PATCH_NAME: APPLICATION_ID getter has no \"$ORIGINAL_PKG\" const-string")
        }

        classDefForEach { classDef ->
            classDef.methods.forEach { method ->
                val impl = method.implementation ?: return@forEach
                val insns = impl.instructions.toList()
                val methodKey = "${method.name}(${method.parameterTypes.joinToString("")})${method.returnType}"
                if (classDef.type == appIdGetter.definingClass && methodKey == "${appIdGetter.name}()Ljava/lang/String;") {
                    return@forEach
                }

                insns.forEachIndexed { idx, ins ->
                    if (ins.opcode != Opcode.CONST_STRING && ins.opcode != Opcode.CONST_STRING_JUMBO) {
                        return@forEachIndexed
                    }
                    val str = ((ins as ReferenceInstruction).reference as? StringReference)?.string
                        ?: return@forEachIndexed

                    val mapped = rewriteExactOrContentUri(str)
                    if (mapped != null) {
                        pendingClassEdits.getOrPut(classDef.type) { mutableListOf() }
                            .add(Triple(methodKey, idx, mapped))
                        providerPermRewrites++
                        return@forEachIndexed
                    }

                    if (str != ORIGINAL_PKG) return@forEachIndexed

                    // Track the register holding "com.whatsapp" across simple moves until a
                    // self-targeting Android Intent/ComponentName/Accessibility call consumes it.
                    var pkgReg = (ins as OneRegisterInstruction).registerA
                    val end = minOf(insns.size, idx + 12)
                    var matchesTargetApi = false
                    for (j in (idx + 1) until end) {
                        val next = insns[j]
                        if (next.opcode == Opcode.MOVE_OBJECT ||
                            next.opcode == Opcode.MOVE_OBJECT_FROM16 ||
                            next.opcode == Opcode.MOVE_OBJECT_16
                        ) {
                            val mv = next as TwoRegisterInstruction
                            if (mv.registerB == pkgReg) {
                                pkgReg = mv.registerA
                            } else if (mv.registerA == pkgReg) {
                                break
                            }
                            continue
                        }
                        val ref = (next as? ReferenceInstruction)?.reference as? MethodReference
                        if (ref != null && ref.toString() in SELF_TARGET_METHODS) {
                            val args = when (next) {
                                is FiveRegisterInstruction ->
                                    listOf(next.registerC, next.registerD, next.registerE, next.registerF, next.registerG)
                                        .take(next.registerCount)
                                is RegisterRangeInstruction ->
                                    (next.startRegister until (next.startRegister + next.registerCount)).toList()
                                else -> emptyList()
                            }
                            // For static/instance calls:
                            //   Intent.setClassName(this, pkg, cls) -> arg index 1
                            //   Intent.setPackage(this, pkg) -> arg index 1
                            //   ComponentName.<init>(this, pkg, cls) -> arg index 1
                            //   AccessibilityNodeInfo.setPackageName(this, pkg) -> arg index 1
                            if (args.getOrNull(1) == pkgReg) {
                                matchesTargetApi = true
                                break
                            }
                        }
                        // Stop if the register is clobbered before a matching call.
                        val writesPkgReg = when {
                            next is OneRegisterInstruction && next.opcode.setsRegister() && next.registerA == pkgReg -> true
                            next is TwoRegisterInstruction && next.opcode.setsRegister() && next.registerA == pkgReg -> true
                            else -> false
                        }
                        if (writesPkgReg) break
                    }

                    if (matchesTargetApi) {
                        pendingClassEdits.getOrPut(classDef.type) { mutableListOf() }
                            .add(Triple(methodKey, idx, targetPkg))
                        intentPkgRewrites++
                    }
                }
            }
        }

        if (intentPkgRewrites == 0) {
            throw PatchException(
                "$CLONE_PATCH_NAME: found 0 hardcoded \"$ORIGINAL_PKG\" Intent/ComponentName calls; " +
                    "refusing to ship a broken clone.",
            )
        }

        pendingClassEdits.forEach { (classType, edits) ->
            val mutableClass = mutableClassDefBy(classType)
            edits.groupBy { it.first }.forEach { (methodKey, methodEdits) ->
                val method = mutableClass.methods.single {
                    "${it.name}(${it.parameterTypes.joinToString("")})${it.returnType}" == methodKey
                }
                val insns = method.implementation!!.instructions.toList()
                methodEdits.forEach { (_, idx, newStr) ->
                    val orig = insns[idx] as OneRegisterInstruction
                    val replacement = if (orig.opcode == Opcode.CONST_STRING_JUMBO) {
                        BuilderInstruction31c(
                            Opcode.CONST_STRING_JUMBO,
                            orig.registerA,
                            ImmutableStringReference(newStr),
                        )
                    } else {
                        BuilderInstruction21c(
                            Opcode.CONST_STRING,
                            orig.registerA,
                            ImmutableStringReference(newStr),
                        )
                    }
                    method.replaceInstruction(idx, replacement)
                }
            }
        }

        log.info(
            "$CLONE_PATCH_NAME: renamed ${renamedPermissions.size} permissions, " +
                "${renamedAuthorities.size} authorities, $appIdRewrites APPLICATION_ID getter, " +
                "$intentPkgRewrites self-target package calls, $providerPermRewrites provider/permission strings -> $targetPkg",
        )
    }
}
