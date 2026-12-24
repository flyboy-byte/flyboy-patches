/*
 * Copyright (C) 2026 piko <https://github.com/crimera/piko> (GPL-3.0, commit 969c49f).
 * Modified for Flyboy Patches: standalone patch without piko-library or settings UI;
 * off by default until tested on a Pixel 9.
 */
package app.morphe.patches.newx

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.InstructionLocation.MatchAfterImmediately
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.methodCall
import app.morphe.patcher.opcode
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.string
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction

private const val FEATURE_SWITCHES_SCOPE = "Lcom/x/featureswitches/"
private const val SUBSCRIPTIONS_SCOPE = "Lcom/x/subscriptions/"
private const val HOME_STATE_SCOPE = "Lcom/x/home/"
private const val HOME_TABBED_SCOPE = "Lcom/x/home/tabbed/"
private const val FUNCTION_PREFIX = "Lkotlin/jvm/functions/Function"
private const val FUNCTION0_DESCRIPTOR = "Lkotlin/jvm/functions/Function0;"

private fun homeNavStateParameterIndex(parameters: List<String>): Int? {
    val callbacks = parameters.filter { it.startsWith(FUNCTION_PREFIX) }
    if (callbacks.size < 3 || callbacks.any { it != FUNCTION0_DESCRIPTOR }) return null
    val candidates = parameters.indices.filter { index ->
        parameters[index].startsWith(HOME_STATE_SCOPE) &&
            !parameters[index].startsWith(HOME_TABBED_SCOPE)
    }
    return candidates.singleOrNull()
}

private object NewXHomeTabbedScaffoldClassFingerprint : Fingerprint(
    definingClass = HOME_TABBED_SCOPE,
    returnType = "V",
    filters = listOf(string("scaffold_home_tabbed")),
)

private object NewXHomeNavUpsellComposableFingerprint : Fingerprint(
    classFingerprint = NewXHomeTabbedScaffoldClassFingerprint,
    returnType = "V",
    custom = { method, _ ->
        val params = method.parameterTypes.map(CharSequence::toString)
        val hasComposeShape =
            params.isNotEmpty() &&
                params.first().startsWith("L") &&
                params.last() == "I" &&
                params.contains("Landroidx/compose/ui/Modifier;") &&
                params.contains("Landroidx/compose/runtime/Composer;")
        hasComposeShape && homeNavStateParameterIndex(params) != null
    },
)

private object NewXHomeNavUpsellTypeFingerprint : Fingerprint(
    definingClass = SUBSCRIPTIONS_SCOPE,
    interfaces = listOf(SUBSCRIPTIONS_SCOPE),
    returnType = "L",
    filters = listOf(
        string("subscriptions_enabled"),
        methodCall(
            opcode = Opcode.INVOKE_INTERFACE,
            definingClass = FEATURE_SWITCHES_SCOPE,
            name = "getBoolean",
            parameters = listOf("Ljava/lang/String;", "Z"),
            returnType = "Z",
        ),
        opcode(Opcode.MOVE_RESULT, MatchAfterImmediately()),
        string("subscriptions_upsells_home_nav_premium_tier_check_enabled"),
        methodCall(
            opcode = Opcode.INVOKE_INTERFACE,
            definingClass = FEATURE_SWITCHES_SCOPE,
            name = "getBoolean",
            parameters = listOf("Ljava/lang/String;", "Z"),
            returnType = "Z",
        ),
        opcode(Opcode.MOVE_RESULT, MatchAfterImmediately()),
        string("subscriptions_upsells_premium_home_nav"),
        methodCall(
            opcode = Opcode.INVOKE_INTERFACE,
            definingClass = FEATURE_SWITCHES_SCOPE,
            name = "getString",
            parameters = listOf("Ljava/lang/String;", "Ljava/lang/String;"),
            returnType = "Ljava/lang/String;",
        ),
        opcode(Opcode.MOVE_RESULT_OBJECT, MatchAfterImmediately()),
    ),
)

private object NewXHomeNavUpsellEnabledFingerprint : Fingerprint(
    definingClass = SUBSCRIPTIONS_SCOPE,
    interfaces = listOf(SUBSCRIPTIONS_SCOPE),
    returnType = "Z",
    parameters = listOf("L"),
    filters = listOf(
        string("subscriptions_enabled"),
        methodCall(
            opcode = Opcode.INVOKE_INTERFACE,
            name = "getBoolean",
            parameters = listOf("Ljava/lang/String;", "Z"),
            returnType = "Z",
        ),
        opcode(Opcode.MOVE_RESULT, MatchAfterImmediately()),
        string("subscriptions_upsells_premium_home_nav_enabled"),
        methodCall(
            opcode = Opcode.INVOKE_INTERFACE,
            name = "getBoolean",
            parameters = listOf("Ljava/lang/String;", "Z"),
            returnType = "Z",
        ),
        opcode(Opcode.MOVE_RESULT, MatchAfterImmediately()),
    ),
)

@Suppress("unused")
val newXHidePremiumUpsellPatch = bytecodePatch(
    name = "NewX: Hide premium upsell",
    description = "Hides the Premium upsell chip from the NewX home top bar (toggleable in Flyboy X Settings).",
    default = false,
) {
    extendWith("extensions/newx.mpe")
    compatibleWith(NewXCompatibility.NEW_X)
    dependsOn(newXSettingsMenuPatch)

    execute {
        markNewXInstalled("installedPremiumUpsell")
        val composeMatches = NewXHomeNavUpsellComposableFingerprint.matchAllOrNull().orEmpty()
        if (composeMatches.isNotEmpty()) {
            val match = composeMatches.singleOrNull()
                ?: throw PatchException(
                    "NewX: Hide premium upsell: expected 1 Compose header, found ${composeMatches.size}",
                )
            val method = match.method
            val params = method.parameterTypes.map(CharSequence::toString)
            val stateIdx = homeNavStateParameterIndex(params)
                ?: throw PatchException("NewX: Hide premium upsell: lost state parameter")
            val stateReg = method.paramStartRegister() +
                params.take(stateIdx).sumOf { if (it == "J" || it == "D") 2 else 1 }
            if (method.paramStartRegister() < 1) {
                throw PatchException("NewX: Hide premium upsell: no local register for v0 scratch")
            }
            method.addInstructions(
                0,
                """
                    invoke-static {}, $NEW_X_SETTINGS->shouldHidePremiumUpsell()Z
                    move-result v0
                    if-eqz v0, :flyboy_keep_upsell
                    const/16 v$stateReg, 0x0
                    :flyboy_keep_upsell
                    nop
                """,
            )
            return@execute
        }

        val typeMatches = NewXHomeNavUpsellTypeFingerprint.matchAllOrNull().orEmpty()
        val enabledMatches = NewXHomeNavUpsellEnabledFingerprint.matchAllOrNull().orEmpty()
        val matches = typeMatches + enabledMatches
        val match = matches.singleOrNull()
            ?: throw PatchException(
                "NewX: Hide premium upsell: expected 1 upsell checker, found ${matches.size}",
            )
        val method = match.method
        if (method.paramStartRegister() < 1) {
            throw PatchException("NewX: Hide premium upsell: no local register for v0 scratch")
        }
        if (match in typeMatches) {
            val startIdx = match.instructionMatches.first().index
            val pairs = method.instructions.drop(startIdx).zipWithNext().mapNotNull { (a, b) ->
                if (a.opcode != Opcode.SGET_OBJECT || b.opcode != Opcode.RETURN_OBJECT) return@mapNotNull null
                val r1 = (a as? OneRegisterInstruction)?.registerA ?: return@mapNotNull null
                val r2 = (b as? OneRegisterInstruction)?.registerA ?: return@mapNotNull null
                if (r1 != r2) return@mapNotNull null
                (a as? ReferenceInstruction)?.reference as? FieldReference
            }.distinctBy { it.toString() }
            val disabledField = pairs.singleOrNull()
                ?: throw PatchException(
                    "NewX: Hide premium upsell: expected 1 disabled upsell field, found ${pairs.size}",
                )
            method.addInstructions(
                0,
                """
                    invoke-static {}, $NEW_X_SETTINGS->shouldHidePremiumUpsell()Z
                    move-result v0
                    if-eqz v0, :flyboy_keep_upsell
                    sget-object v0, ${disabledField.definingClass}->${disabledField.name}:${disabledField.type}
                    return-object v0
                    :flyboy_keep_upsell
                    nop
                """,
            )
        } else {
            method.addInstructions(
                0,
                """
                    invoke-static {}, $NEW_X_SETTINGS->shouldHidePremiumUpsell()Z
                    move-result v0
                    if-eqz v0, :flyboy_keep_upsell
                    const/4 v0, 0x0
                    return v0
                    :flyboy_keep_upsell
                    nop
                """,
            )
        }
    }
}
