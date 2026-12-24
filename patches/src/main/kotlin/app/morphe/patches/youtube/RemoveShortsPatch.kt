/*
 * Flyboy Patches - standalone YouTube Remove Shorts patch.
 * Guts Shorts completely without touching Morphe's YouTube settings or MORPHE_BRANDING.TXT:
 *   1. Blocks every Short from opening or playing (ShortsPlaybackIntent -> return-void).
 *   2. Hides the Shorts bottom navigation bar tab (TAB_SHORTS / TAB_SHORTS_CAIRO).
 *   3. Removes Shorts shelves, grids, carousels, and cells from Home, Search, Subs, Channel & History
 *      via YouTube's Litho component parser (returns EmptyComponent).
 *
 * Lives in app.morphe.extension.flyboy.youtube so it stacks cleanly alongside official Morphe.
 */
package app.morphe.patches.youtube

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.InstructionLocation.MatchAfterWithin
import app.morphe.patcher.checkCast
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.fieldAccess
import app.morphe.patcher.methodCall
import app.morphe.patcher.opcode
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.string
import app.morphe.patcher.util.addInstructionsAtControlFlowLabel
import app.morphe.patcher.util.addPatchInterface
import app.morphe.patcher.util.getFreeRegisterProvider
import app.morphe.patcher.util.getReference
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.util.MethodUtil

private const val SHORTS_KILLER = "Lapp/morphe/extension/flyboy/youtube/ShortsKiller;"
private const val ELEMENT_BYTES_INTERFACE =
    "Lapp/morphe/extension/flyboy/youtube/ShortsKiller\$ElementBytes;"
private const val PIVOT_BAR = "Lcom/google/android/libraries/youtube/rendering/ui/pivotbar/PivotBar;"

// --- Layer 1: Playback intent block ---
private object ShortsPlaybackIntentFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PROTECTED, AccessFlags.FINAL),
    returnType = "V",
    parameters = listOf("L", "Ljava/util/Map;", "J", "Ljava/lang/String;"),
    filters = listOf(
        string("PLAYBACK_START_DESCRIPTOR_MUTATOR"),
        string("com.google.android.apps.youtube.app.endpoint.flags"),
        string("com.google.android.libraries.youtube.rendering.elements.sender_view"),
    ),
)

private object ShortsPlaybackIntentLegacyFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PROTECTED, AccessFlags.FINAL),
    returnType = "V",
    parameters = listOf("L", "Ljava/util/Map;", "J", "Ljava/lang/String;"),
    filters = listOf(
        string("com.google.android.apps.youtube.app.endpoint.flags"),
        string("ReelWatchFragmentArgs"),
        string("reels_fragment_descriptor"),
    ),
)

// --- Layer 2: Bottom navigation bar Shorts tab ---
private object PivotBarConstructorFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.CONSTRUCTOR),
    filters = listOf(
        string("com.google.android.apps.youtube.app.endpoint.flags"),
    ),
)

private object InitializeButtonsFingerprint : Fingerprint(
    classFingerprint = PivotBarConstructorFingerprint,
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "V",
    filters = listOf(
        string("FEvideo_picker"),
    ),
)

private object NavigationEnumFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.STATIC, AccessFlags.CONSTRUCTOR),
    strings = listOf(
        "PIVOT_HOME",
        "TAB_SHORTS",
        "CREATION_TAB_LARGE",
        "PIVOT_SUBSCRIPTIONS",
        "TAB_ACTIVITY",
        "VIDEO_LIBRARY_WHITE",
        "INCOGNITO_CIRCLE",
    ),
    custom = { _, classDef -> !classDef.type.startsWith("Lapp/morphe") },
)

private object PivotBarCreateStyledViewFingerprint : Fingerprint(
    definingClass = PIVOT_BAR,
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "Landroid/view/View;",
    parameters = listOf("L", "Z", "I", "L"),
)

private object PivotBarCreateDrawableViewFingerprint : Fingerprint(
    definingClass = PIVOT_BAR,
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "Landroid/view/View;",
    custom = { method, _ -> method.parameterTypes.firstOrNull() == "Landroid/graphics/drawable/Drawable;" },
)

private object PivotBarCreateResourceIntViewFingerprint : Fingerprint(
    definingClass = PIVOT_BAR,
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "Landroid/view/View;",
    custom = { method, _ -> method.parameterTypes.firstOrNull() == "I" },
)

// --- Layer 3: Litho Shorts shelf / grid / carousel removal ---
private object EmptyComponentParentFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PRIVATE, AccessFlags.CONSTRUCTOR),
    parameters = listOf(),
    filters = listOf(string("EmptyComponent")),
)

private object EmptyComponentFingerprint : Fingerprint(
    classFingerprint = EmptyComponentParentFingerprint,
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.STATIC),
    returnType = "L",
    parameters = listOf("L"),
)

private object AccessibilityIdFingerprint : Fingerprint(
    filters = listOf(
        methodCall(opcode = Opcode.INVOKE_INTERFACE, parameters = listOf(), returnType = "Ljava/lang/String;"),
        string("primary_image", location = MatchAfterWithin(5)),
    ),
)

private object ProtobufBufferEncodeFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "[B",
    parameters = listOf(),
    filters = listOf(
        fieldAccess(
            opcode = Opcode.IGET_OBJECT,
            definingClass = "this",
            type = "Lcom/google/android/libraries/elements/adl/UpbMessage;",
        ),
        methodCall(
            definingClass = "Lcom/google/android/libraries/elements/adl/UpbMessage;",
            name = "jniEncode",
        ),
    ),
)

@Suppress("unused")
val removeShortsPatch = bytecodePatch(
    name = "Remove Shorts",
    description = "Guts YouTube Shorts automatically: blocks playback, hides the bottom-bar tab, and strips Shorts shelves from Home, Search, Subs, Channel & History. Stacks cleanly with official Morphe Patches.",
    default = false,
) {
    extendWith("extensions/flyboy-youtube.mpe")
    compatibleWith(YouTubeCompatibility.YOUTUBE)

    execute {
        // 1. Block Shorts playback unconditionally.
        val playbackMatches = ShortsPlaybackIntentFingerprint.matchAllOrNull().orEmpty()
            .distinctBy { it.originalMethod.toString() }
            .ifEmpty {
                ShortsPlaybackIntentLegacyFingerprint.matchAllOrNull().orEmpty()
                    .distinctBy { it.originalMethod.toString() }
            }
        val playbackMatch = playbackMatches.singleOrNull()
            ?: throw PatchException(
                "Remove Shorts: expected 1 Shorts playback intent handler, found ${playbackMatches.size}",
            )
        playbackMatch.method.addInstructions(0, "return-void")

        // 2. Hide Shorts bottom-bar tab automatically.
        val navEnumClass = NavigationEnumFingerprint.classDef.type
        val styledTabMethod = PivotBarCreateStyledViewFingerprint.methodOrNull
        val drawableTabMethod = PivotBarCreateDrawableViewFingerprint.methodOrNull
        val resIntTabMethod = PivotBarCreateResourceIntViewFingerprint.methodOrNull
        val initButtons = InitializeButtonsFingerprint.method
        val tabHooks = initButtons.instructions.withIndex().mapNotNull { (idx, ins) ->
            val ref = ins.getReference<MethodReference>() ?: return@mapNotNull null
            val hookCall = when {
                ins.opcode == Opcode.INVOKE_STATIC && ref.definingClass == navEnumClass ->
                    "onNavigationEnum(Ljava/lang/Object;)V"
                listOfNotNull(styledTabMethod, drawableTabMethod, resIntTabMethod)
                    .any { MethodUtil.methodSignaturesMatch(ref, it) } ->
                    "onNavigationTabView(Landroid/view/View;)V"
                else -> null
            } ?: return@mapNotNull null
            val moveResult = initButtons.instructions.getOrNull(idx + 1) ?: return@mapNotNull null
            if (moveResult.opcode != Opcode.MOVE_RESULT_OBJECT) return@mapNotNull null
            val reg = (moveResult as OneRegisterInstruction).registerA
            Triple(idx + 2, reg, hookCall)
        }
        // Insert bottom-up so earlier instruction indices stay valid.
        tabHooks.sortedByDescending { it.first }.forEach { (insertAt, reg, hookCall) ->
            initButtons.addInstructions(
                insertAt,
                "invoke-static/range { v$reg .. v$reg }, $SHORTS_KILLER->$hookCall",
            )
        }

        // 3. Expose element protobuf bytes via our own interface (zero collision with Morphe).
        ProtobufBufferEncodeFingerprint.let {
            it.classDef.addPatchInterface(
                ELEMENT_BYTES_INTERFACE,
                "flyboy_getElementBytes",
                it.method,
            )
        }

        // 4. Filter Shorts shelves/grids/carousels & generic Search/feed Short cards in Litho.
        val emptyBuilder = EmptyComponentFingerprint.method
        val emptyField = classDefBy(emptyBuilder.returnType).fields.single()
        val accessibilityIdMethod = AccessibilityIdFingerprint.instructionMatches.first().methodReference
        val componentCreate = Fingerprint(
            returnType = "L",
            filters = listOf(
                opcode(Opcode.IF_EQZ),
                checkCast(type = accessibilityIdMethod.definingClass, location = MatchAfterWithin(5)),
                opcode(Opcode.RETURN_OBJECT),
                string("Element missing correct type extension"),
                string("Element missing type"),
            ),
        )
        componentCreate.method.apply {
            val checkCastIndex = componentCreate.instructionMatches[1].index
            val missingTypeExtIndex = componentCreate.instructionMatches[3].index
            // Pick the last return-object before the error branch so we still hook the real return
            // even if official Morphe's LithoFilterPatch already injected its own early return.
            val insertIndex = (missingTypeExtIndex - 1 downTo checkCastIndex + 1).firstOrNull {
                getInstruction(it).opcode == Opcode.RETURN_OBJECT
            } ?: componentCreate.instructionMatches[2].index
            val buttonViewModelReg = getInstruction<OneRegisterInstruction>(checkCastIndex).registerA
            val origReturnReg = getInstruction<OneRegisterInstruction>(insertIndex).registerA
            val regs = getFreeRegisterProvider(insertIndex, 2, buttonViewModelReg, origReturnReg)
            val ctxReg = regs.getFreeRegister()
            val flagReg = regs.getFreeRegister()
            // Overwrite origReturnReg instead of adding another return-object so Morphe's
            // fingerprint still matches cleanly if Flyboy runs before official Morphe.
            addInstructionsAtControlFlowLabel(
                insertIndex,
                """
                    move-object/from16 v$ctxReg, p2
                    move-object/from16 v$flagReg, p3
                    invoke-static { v$ctxReg, v$flagReg }, $SHORTS_KILLER->isShortsElement(Ljava/lang/Object;Ljava/lang/Object;)Z
                    move-result v$flagReg
                    if-eqz v$flagReg, :flyboy_keep_component
                    move-object/from16 v$flagReg, p1
                    invoke-static { v$flagReg }, $emptyBuilder
                    move-result-object v$flagReg
                    iget-object v$flagReg, v$flagReg, $emptyField
                    move-object/from16 v$origReturnReg, v$flagReg
                    :flyboy_keep_component
                    nop
                """,
            )
        }
    }
}
