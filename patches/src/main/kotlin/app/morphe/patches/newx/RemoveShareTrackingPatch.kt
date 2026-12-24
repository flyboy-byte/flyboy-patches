/*
 * Copyright (C) 2026 piko <https://github.com/crimera/piko> (GPL-3.0, commit 969c49f).
 * Modified for Flyboy Patches: standalone patch stripping s= and a= tracking params at patch time.
 */
package app.morphe.patches.newx

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.InstructionLocation.MatchAfterImmediately
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.methodCall
import app.morphe.patcher.opcode
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.string
import app.morphe.patcher.util.addInstructionsAtControlFlowLabel
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction

private const val STRING = "Ljava/lang/String;"
private const val STRIP_TRACKING =
    "Lapp/morphe/extension/newx/ProductivityFilter;->stripTrackingParams(Ljava/lang/String;)Ljava/lang/String;"

private object ShareAttributionUrlBuilderFingerprint : Fingerprint(
    returnType = STRING,
    parameters = listOf(STRING, "L"),
    filters = listOf(
        methodCall(name = "getCode", parameters = emptyList(), returnType = STRING),
        opcode(Opcode.MOVE_RESULT_OBJECT, location = MatchAfterImmediately()),
        string("s="),
        methodCall(opcode = Opcode.INVOKE_STATIC, returnType = STRING, location = MatchAfterImmediately()),
        opcode(Opcode.MOVE_RESULT_OBJECT, location = MatchAfterImmediately()),
        opcode(Opcode.RETURN_OBJECT, location = MatchAfterImmediately()),
    ),
    custom = { method, _ -> AccessFlags.STATIC.isSet(method.accessFlags) },
)

@Suppress("unused")
val newXRemoveShareTrackingPatch = bytecodePatch(
    name = "NewX: Remove share tracking parameters",
    description = "Strips s= and a= attribution parameters from shared X URLs (toggleable in Flyboy X Settings).",
    default = false,
) {
    extendWith("extensions/newx.mpe")
    compatibleWith(NewXCompatibility.NEW_X)
    dependsOn(newXSettingsMenuPatch)

    execute {
        markNewXInstalled("installedShareTracking")
        val matches = ShareAttributionUrlBuilderFingerprint.matchAllOrNull().orEmpty()
        val match = matches.singleOrNull()
            ?: throw PatchException(
                "NewX: Remove share tracking: expected 1 attribution URL builder, found ${matches.size}",
            )
        val method = match.method
        val returns = method.instructions.withIndex().filter { it.value.opcode == Opcode.RETURN_OBJECT }
        val ret = returns.singleOrNull()
            ?: throw PatchException("NewX: Remove share tracking: expected 1 return, found ${returns.size}")
        val reg = (ret.value as OneRegisterInstruction).registerA
        method.addInstructionsAtControlFlowLabel(
            ret.index,
            """
                invoke-static/range { v$reg .. v$reg }, $STRIP_TRACKING
                move-result-object v$reg
            """,
        )
    }
}
