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

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.StringComparisonType
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.string
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import com.android.tools.smali.dexlib2.AccessFlags

/** Sends "typing…" and "recording audio…" (WaEnhancer loadGhostModeMethod). Has an int parameter: 0 typing, 1 recording. */
internal object SendComposingFingerprint : Fingerprint(
    filters = listOf(string("HandleMeComposing/sendComposing", StringComparisonType.CONTAINS)),
)

/** Tells the server you are online (WaEnhancer loadFreezeSeenMethod). Last seen is set from this. */
internal object SetAvailableFingerprint : Fingerprint(
    filters = listOf(string("presencestatemanager/setAvailable/new-state", StringComparisonType.CONTAINS)),
)

/** Writes a view-once message row (WaEnhancer loadViewOnceMethod starts here). */
internal object InsertViewOnceFingerprint : Fingerprint(
    filters = listOf(string("INSERT_VIEW_ONCE_SQL", StringComparisonType.CONTAINS)),
)

/** A method of the message class FMessage (WaEnhancer loadFMessageClass). */
internal object FMessageFingerprint : Fingerprint(
    filters = listOf(string("FMessage/getSenderUserJid/key.id", StringComparisonType.CONTAINS)),
)

internal fun MutableMethod.localRegisters(): Int {
    val impl = implementation ?: return 0
    val params = parameterTypes.sumOf { if (it == "J" || it == "D") 2 else 1 } +
        if (AccessFlags.STATIC.isSet(accessFlags)) 0 else 1
    return impl.registerCount - params
}

internal fun MutableMethod.requireWaLocals(patch: String, count: Int) {
    val locals = localRegisters()
    if (locals < count) {
        throw PatchException("$patch: $definingClass->$name has $locals local register(s), needs $count")
    }
}

/** Smali that returns at once from a method returning [returnType] (needs one local for non-void). */
internal fun earlyReturn(returnType: String): String = when {
    returnType == "V" -> "return-void"
    returnType.startsWith("L") || returnType.startsWith("[") -> "const/4 v0, 0x0\nreturn-object v0"
    returnType == "J" || returnType == "D" -> "const-wide/16 v0, 0x0\nreturn-wide v0"
    else -> "const/4 v0, 0x0\nreturn v0"
}
