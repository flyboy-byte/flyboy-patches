/*
 * Copyright (C) 2026 piko <https://github.com/crimera/piko> (GPL-3.0).
 * Modified for Flyboy Patches: standalone patch opening canonical expanded URLs without t.co,
 * using zero-pressure static helpers on UrlEntity and no settings UI.
 */
package app.morphe.patches.newx

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.InstructionLocation
import app.morphe.patcher.InstructionLocation.MatchAfterImmediately
import app.morphe.patcher.Match
import app.morphe.patcher.checkCast
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.extensions.InstructionExtensions.removeInstruction
import app.morphe.patcher.fieldAccess
import app.morphe.patcher.instanceOf
import app.morphe.patcher.methodCall
import app.morphe.patcher.newInstance
import app.morphe.patcher.opcode
import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.string
import app.morphe.patcher.util.addInstructionsAtControlFlowLabel
import app.morphe.patcher.util.getReference
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.patcher.util.registersUsed
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.MethodImplementationBuilder
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.OffsetInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.iface.reference.TypeReference
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter

private const val STRING_DESCRIPTOR = "Ljava/lang/String;"
private const val OBJECT_DESCRIPTOR = "Ljava/lang/Object;"
private const val URI = "Landroid/net/Uri;"
private const val PROFILE_HEADER_SCOPE = "Lcom/x/profile/header/"
private const val RESOLVE_CARD_URL =
    "Lapp/morphe/extension/newx/ProductivityFilter;->resolveCanonicalCardUrl(Ljava/lang/Object;Ljava/lang/String;)Ljava/lang/String;"

private const val POST_URL_FIELD_FILTER_INDEX = 3
private const val TEXT_ENTITY_URL_FIELD_FILTER_INDEX = 5
private const val RICH_TEXT_DISPLAY_URL_FIELD_FILTER_INDEX = 2
private const val PROFILE_LINK_DISPLAY_URL_FIELD_FILTER_INDEX = 0
private const val PROFILE_LINK_OPEN_URL_FIELD_FILTER_INDEX = 1

private object UrlEntityModelFingerprint : Fingerprint(
    definingClass = "Lcom/x/models/text/",
    name = "toString",
    returnType = STRING_DESCRIPTOR,
    parameters = emptyList(),
    filters = listOf(string("UrlEntity(displayUrl=")),
)

private object MentionEntityModelFingerprint : Fingerprint(
    definingClass = "Lcom/x/models/text/",
    name = "toString",
    returnType = STRING_DESCRIPTOR,
    parameters = emptyList(),
    filters = listOf(string("MentionEntity(userId="), string(", startIdx=")),
)

private object ContextualPostModelFingerprint : Fingerprint(
    definingClass = "Lcom/x/models/",
    name = "toString",
    returnType = STRING_DESCRIPTOR,
    parameters = emptyList(),
    filters = listOf(string("ContextualPost(canonicalPost="), string(", quotedPost=")),
)

private object CardUrlActionModelFingerprint : Fingerprint(
    definingClass = "Lcom/x/cards/api/",
    name = "toString",
    returnType = STRING_DESCRIPTOR,
    parameters = emptyList(),
    filters = listOf(string("Url(url=")),
)

private data class UrlEntityFields(
    val type: String,
    val displayUrl: FieldReference,
    val expandedUrl: FieldReference,
    val url: FieldReference,
)

private data class InlinedUrlPickerSite(
    val gateIndex: Int,
    val selectedRegister: Int,
    val expandedRegister: Int,
    val continuationIndex: Int,
)

private sealed interface UrlPickerShape {
    data class Extracted(val match: Match) : UrlPickerShape
    data class Inlined(val match: Match, val sites: List<InlinedUrlPickerSite>) : UrlPickerShape
}

private val BASIC_BLOCK_BOUNDARY_OPCODES = setOf(
    Opcode.GOTO, Opcode.GOTO_16, Opcode.GOTO_32,
    Opcode.IF_EQ, Opcode.IF_NE, Opcode.IF_LT, Opcode.IF_GE, Opcode.IF_GT, Opcode.IF_LE,
    Opcode.IF_EQZ, Opcode.IF_NEZ, Opcode.IF_LTZ, Opcode.IF_GEZ, Opcode.IF_GTZ, Opcode.IF_LEZ,
    Opcode.PACKED_SWITCH, Opcode.SPARSE_SWITCH,
    Opcode.RETURN_VOID, Opcode.RETURN, Opcode.RETURN_WIDE, Opcode.RETURN_OBJECT, Opcode.THROW,
)

private fun uriParseCall() = methodCall(
    opcode = Opcode.INVOKE_STATIC,
    definingClass = URI,
    name = "parse",
    parameters = listOf(STRING_DESCRIPTOR),
    returnType = URI,
)

private fun uriAuthorityCall(
    location: InstructionLocation = InstructionLocation.MatchAfterAnywhere(),
) = methodCall(
    opcode = Opcode.INVOKE_VIRTUAL,
    definingClass = URI,
    name = "getAuthority",
    parameters = emptyList(),
    returnType = STRING_DESCRIPTOR,
    location = location,
)

@Suppress("unused")
val newXOpenCanonicalUrlsPatch = bytecodePatch(
    name = "NewX: Open canonical URLs",
    description = "Opens expanded canonical URLs directly instead of shortened t.co links (toggleable in Flyboy X Settings).",
    default = false,
) {
    extendWith("extensions/newx.mpe")
    compatibleWith(NewXCompatibility.NEW_X)
    dependsOn(newXSettingsMenuPatch)

    execute {
        markNewXInstalled("installedCanonicalUrls")
        val urlEntityMatch = UrlEntityModelFingerprint.matchAllOrNull().orEmpty()
            .distinctBy { it.originalMethod.toString() }
            .singleOrNull()
            ?: throw PatchException("NewX: Open canonical URLs: expected 1 UrlEntity model")
        val fields = resolveUrlEntityFields(urlEntityMatch)

        val mentionType = MentionEntityModelFingerprint.matchAllOrNull().orEmpty()
            .distinctBy { it.originalClassDef.type }
            .singleOrNull()?.originalClassDef?.type
            ?: throw PatchException("NewX: Open canonical URLs: expected 1 MentionEntity model")
        val contextualPostType = ContextualPostModelFingerprint.matchAllOrNull().orEmpty()
            .distinctBy { it.originalClassDef.type }
            .singleOrNull()?.originalClassDef?.type
            ?: throw PatchException("NewX: Open canonical URLs: expected 1 ContextualPost model")

        val expandedOrUrlRef = installPreferredUrlHelper(
            ownerType = fields.type,
            helperName = "flyboy_expandedOrUrl",
            expanded = fields.expandedUrl,
            fallback = fields.url,
        )
        val expandedOrDisplayRef = installPreferredUrlHelper(
            ownerType = fields.type,
            helperName = "flyboy_expandedOrDisplayUrl",
            expanded = fields.expandedUrl,
            fallback = fields.displayUrl,
        )

        val textEntityNavigation = Fingerprint(
            definingClass = "Lcom/x/navigation/",
            returnType = "V",
            custom = { method, _ ->
                val params = method.parameterTypes.map(CharSequence::toString)
                params.size in 2..3 && params.all { it.startsWith("L") }
            },
            filters = listOf(
                instanceOf(mentionType),
                instanceOf(fields.type),
                fieldAccess(opcode = Opcode.IGET_OBJECT, reference = fields.expandedUrl),
                uriParseCall(),
                uriAuthorityCall(),
                fieldAccess(opcode = Opcode.IGET_OBJECT, reference = fields.url),
            ),
        ).requireSingle("text-entity navigation")

        val urlPicker = resolveUrlPickerShape(textEntityNavigation.originalClassDef.type)

        val postLinkClick = Fingerprint(
            definingClass = "Lcom/x/urt/items/post/",
            returnType = "V",
            custom = { method, _ ->
                val params = method.parameterTypes.map(CharSequence::toString)
                params.getOrNull(1) == contextualPostType && params.all { it.startsWith("L") }
            },
            filters = listOf(
                fieldAccess(opcode = Opcode.IGET_OBJECT, reference = fields.expandedUrl),
                uriParseCall(),
                uriAuthorityCall(),
                fieldAccess(opcode = Opcode.IGET_OBJECT, reference = fields.url),
                methodCall(opcode = Opcode.INVOKE_INTERFACE, name = "getId", parameters = emptyList(), returnType = "L"),
                fieldAccess(opcode = Opcode.IGET_WIDE, type = "J"),
            ),
        ).requireSingle("post link click handler")

        replaceFieldReadWithHelper(postLinkClick, POST_URL_FIELD_FILTER_INDEX, expandedOrUrlRef)
        replaceFieldReadWithHelper(textEntityNavigation, TEXT_ENTITY_URL_FIELD_FILTER_INDEX, expandedOrUrlRef)
        patchUrlPicker(urlPicker)

        val profileLinkMatch = Fingerprint(
            returnType = OBJECT_DESCRIPTOR,
            parameters = listOf(OBJECT_DESCRIPTOR),
            filters = listOf(
                fieldAccess(opcode = Opcode.IGET_OBJECT, reference = fields.displayUrl),
                fieldAccess(opcode = Opcode.IGET_OBJECT, reference = fields.url),
                newInstance(PROFILE_HEADER_SCOPE),
            ),
        ).requireSingle("profile link values")
        replaceFieldReadWithHelper(profileLinkMatch, PROFILE_LINK_OPEN_URL_FIELD_FILTER_INDEX, expandedOrUrlRef)
        replaceFieldReadWithHelper(profileLinkMatch, PROFILE_LINK_DISPLAY_URL_FIELD_FILTER_INDEX, expandedOrDisplayRef)

        val richTextDisplayMatch = Fingerprint(
            definingClass = "Lcom/x/ui/common/text/",
            filters = listOf(
                instanceOf(fields.type),
                checkCast(fields.type),
                fieldAccess(opcode = Opcode.IGET_OBJECT, reference = fields.displayUrl),
            ),
        ).requireSingle("rich-text URL display")
        replaceFieldReadWithHelper(richTextDisplayMatch, RICH_TEXT_DISPLAY_URL_FIELD_FILTER_INDEX, expandedOrDisplayRef)

        val cardUrlActionType = CardUrlActionModelFingerprint.matchAllOrNull().orEmpty()
            .distinctBy { it.originalClassDef.type }
            .singleOrNull()?.originalClassDef?.type
            ?: throw PatchException("NewX: Open canonical URLs: expected 1 card URL action model")
        patchCardNavigation(cardUrlActionType, contextualPostType)
    }
}

private fun Fingerprint.requireSingle(label: String): Match {
    val matches = matchAllOrNull().orEmpty().distinctBy { it.originalMethod.toString() }
    return matches.singleOrNull()
        ?: throw PatchException("NewX: Open canonical URLs: expected 1 $label, found ${matches.size}")
}

private fun resolveUrlEntityFields(match: Match): UrlEntityFields {
    val owner = match.originalClassDef.type
    val instructions = match.originalMethod.implementation?.instructions?.toList()
        ?: throw PatchException("NewX: Open canonical URLs: UrlEntity toString has no body")
    listOf("UrlEntity(displayUrl=", ", expandedUrl=", ", url=").forEach { label ->
        val count = instructions.count { it.getReference<StringReference>()?.string == label }
        if (count != 1) {
            throw PatchException("NewX: Open canonical URLs: expected 1 '$label' in UrlEntity.toString, found $count")
        }
    }
    val orderedReads = instructions.mapNotNull { ins ->
        if (ins.opcode != Opcode.IGET_OBJECT) return@mapNotNull null
        ins.getReference<FieldReference>()?.takeIf { it.definingClass == owner && it.type == STRING_DESCRIPTOR }
    }
    if (orderedReads.size != 3 || orderedReads.distinctBy(FieldReference::toString).size != 3) {
        throw PatchException("NewX: Open canonical URLs: expected 3 ordered String fields in UrlEntity.toString")
    }
    val declared = match.originalClassDef.fields.filter {
        it.type == STRING_DESCRIPTOR && !AccessFlags.STATIC.isSet(it.accessFlags)
    }
    if (declared.size != 3) {
        throw PatchException("NewX: Open canonical URLs: expected 3 instance String fields on UrlEntity")
    }
    val resolved = orderedReads.map { read ->
        declared.singleOrNull { it.toString() == read.toString() }
            ?: throw PatchException("NewX: Open canonical URLs: missing field $read on UrlEntity")
    }
    return UrlEntityFields(owner, resolved[0], resolved[1], resolved[2])
}

private fun BytecodePatchContext.installPreferredUrlHelper(
    ownerType: String,
    helperName: String,
    expanded: FieldReference,
    fallback: FieldReference,
): String {
    val owner = mutableClassDefBy(ownerType)
    if (AccessFlags.INTERFACE.isSet(owner.accessFlags)) {
        throw PatchException("NewX: Open canonical URLs: UrlEntity $ownerType is an interface")
    }
    val existing = owner.methods.firstOrNull { it.name == helperName && it.parameterTypes.size == 1 }
    if (existing == null) {
        val impl = MethodImplementationBuilder(2).apply {
            addInstruction(BuilderInstruction10x(Opcode.NOP))
        }.methodImplementation
        val helper = MutableMethod(
            ImmutableMethod(
                ownerType,
                helperName,
                listOf(ImmutableMethodParameter(ownerType, emptySet(), null)),
                STRING_DESCRIPTOR,
                AccessFlags.PUBLIC.value or AccessFlags.STATIC.value,
                emptySet(),
                emptySet(),
                impl,
            ),
        )
        helper.addInstructions(
            0,
            """
                invoke-static {}, $NEW_X_SETTINGS->useCanonicalUrls()Z
                move-result v0
                if-eqz v0, :use_fallback
                iget-object v0, p0, ${expanded.definingClass}->${expanded.name}:${expanded.type}
                if-nez v0, :use_expanded
                :use_fallback
                iget-object v0, p0, ${fallback.definingClass}->${fallback.name}:${fallback.type}
                :use_expanded
                return-object v0
            """,
        )
        owner.methods.add(helper)
    }
    return "$ownerType->$helperName($ownerType)$STRING_DESCRIPTOR"
}

private fun replaceFieldReadWithHelper(match: Match, filterIndex: Int, helperRef: String) {
    val method = match.method
    val idx = match.instructionMatches[filterIndex].index
    val ins = method.instructions[idx] as? TwoRegisterInstruction
        ?: throw PatchException("NewX: Open canonical URLs: expected iget-object at $idx")
    if (method.instructions[idx].opcode != Opcode.IGET_OBJECT) {
        throw PatchException("NewX: Open canonical URLs: expected IGET_OBJECT at $idx")
    }
    val dest = ins.registerA
    val entity = ins.registerB
    if (dest > 0xff) {
        throw PatchException("NewX: Open canonical URLs: destination register v$dest exceeds 8-bit limit")
    }
    method.addInstructionsAtControlFlowLabel(
        idx,
        """
            invoke-static/range { v$entity .. v$entity }, $helperRef
            move-result-object v$dest
        """,
    )
    method.removeInstruction(idx + 2)
}

private fun resolveUrlPickerShape(navigationOwner: String): UrlPickerShape {
    val extracted = Fingerprint(
        definingClass = navigationOwner,
        parameters = listOf(STRING_DESCRIPTOR, STRING_DESCRIPTOR),
        returnType = STRING_DESCRIPTOR,
        filters = listOf(
            opcode(Opcode.IF_EQZ),
            methodCall(
                opcode = Opcode.INVOKE_STATIC,
                definingClass = navigationOwner,
                parameters = listOf(STRING_DESCRIPTOR),
                returnType = STRING_DESCRIPTOR,
            ),
            opcode(Opcode.MOVE_RESULT_OBJECT, location = MatchAfterImmediately()),
            uriParseCall(),
            opcode(Opcode.MOVE_RESULT_OBJECT, location = MatchAfterImmediately()),
            uriAuthorityCall(location = MatchAfterImmediately()),
        ),
        custom = { method, _ -> AccessFlags.STATIC.isSet(method.accessFlags) },
    ).matchAllOrNull().orEmpty().distinctBy { it.originalMethod.toString() }
        .map(UrlPickerShape::Extracted)

    val inlined = Fingerprint(
        definingClass = navigationOwner,
        returnType = "V",
        filters = listOf(uriParseCall(), uriAuthorityCall()),
    ).matchAllOrNull().orEmpty().distinctBy { it.originalMethod.toString() }
        .mapNotNull { match ->
            match.method.resolveInlinedSites(navigationOwner)
                .takeIf { it.size == 2 }
                ?.let { UrlPickerShape.Inlined(match, it) }
        }

    return (extracted + inlined).singleOrNull()
        ?: throw PatchException("NewX: Open canonical URLs: expected 1 URL picker shape, found ${extracted.size + inlined.size}")
}

private fun patchUrlPicker(shape: UrlPickerShape) {
    when (shape) {
        is UrlPickerShape.Extracted -> {
            val method = shape.match.method
            val expandedReg = method.paramStartRegister() + 1
            if (expandedReg > 0xff || method.paramStartRegister() < 1) {
                throw PatchException("NewX: Open canonical URLs: extracted picker needs v0 scratch and 8-bit expanded register")
            }
            method.addInstructions(
                0,
                """
                    invoke-static {}, $NEW_X_SETTINGS->useCanonicalUrls()Z
                    move-result v0
                    if-eqz v0, :keep_base
                    if-eqz v$expandedReg, :keep_base
                    return-object v$expandedReg
                    :keep_base
                    nop
                """,
            )
        }
        is UrlPickerShape.Inlined -> {
            val method = shape.match.method
            shape.sites.sortedByDescending(InlinedUrlPickerSite::gateIndex).forEach { site ->
                if (site.selectedRegister !in 0..15 || site.expandedRegister !in 0..15) {
                    throw PatchException("NewX: Open canonical URLs: inlined picker requires 4-bit registers")
                }
                // Zero-scratch, runtime-gated selection: leaves base untouched when toggle is off.
                method.addInstructionsAtControlFlowLabel(
                    site.gateIndex,
                    """
                        invoke-static { v${site.selectedRegister}, v${site.expandedRegister} }, $NEW_X_SETTINGS->pickCanonicalUrl(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;
                        move-result-object v${site.selectedRegister}
                    """,
                )
            }
        }
    }
}

private fun Method.resolveInlinedSites(owner: String): List<InlinedUrlPickerSite> {
    val code = implementation?.instructions?.toList() ?: return emptyList()
    return code.indices.mapNotNull { parseIndex ->
        val parseArgs = code[parseIndex].registersUsed
        if (parseArgs.size != 1) return@mapNotNull null
        val parseRef = code[parseIndex].getReference<MethodReference>() ?: return@mapNotNull null
        if (code[parseIndex].opcode != Opcode.INVOKE_STATIC ||
            parseRef.definingClass != URI ||
            parseRef.name != "parse" ||
            parseRef.parameterTypes.map(CharSequence::toString) != listOf(STRING_DESCRIPTOR) ||
            parseRef.returnType != URI
        ) return@mapNotNull null
        val normalizedReg = parseArgs.single()
        val parseRes = code.getOrNull(parseIndex + 1) as? OneRegisterInstruction ?: return@mapNotNull null
        if (code[parseIndex + 1].opcode != Opcode.MOVE_RESULT_OBJECT) return@mapNotNull null
        val authCall = code.getOrNull(parseIndex + 2) ?: return@mapNotNull null
        val authRef = authCall.getReference<MethodReference>() ?: return@mapNotNull null
        if (authCall.opcode != Opcode.INVOKE_VIRTUAL ||
            authRef.definingClass != URI ||
            authRef.name != "getAuthority" ||
            authRef.parameterTypes.isNotEmpty() ||
            authRef.returnType != STRING_DESCRIPTOR ||
            authCall.registersUsed != listOf(parseRes.registerA)
        ) return@mapNotNull null

        val blockStart = code.basicBlockStart(parseIndex)
        val normSrc = (blockStart until parseIndex).mapNotNull { i ->
            val ins = code[i]
            val ref = ins.getReference<MethodReference>() ?: return@mapNotNull null
            val res = code.getOrNull(i + 1) as? OneRegisterInstruction ?: return@mapNotNull null
            if (ins.opcode == Opcode.INVOKE_STATIC &&
                ref.definingClass == owner &&
                ref.parameterTypes.map(CharSequence::toString) == listOf(STRING_DESCRIPTOR) &&
                ref.returnType == STRING_DESCRIPTOR &&
                ins.registersUsed.size == 1 &&
                code[i + 1].opcode == Opcode.MOVE_RESULT_OBJECT &&
                res.registerA == normalizedReg
            ) i to ins.registersUsed.single() else null
        }.singleOrNull() ?: return@mapNotNull null

        val normBlockStart = code.basicBlockStart(normSrc.first)
        val expandedReg = normSrc.second
        val gateIndex = code.indices.filter { i ->
            val branch = code[i] as? OneRegisterInstruction
            code[i].opcode == Opcode.IF_EQZ &&
                branch?.registerA == expandedReg &&
                (i + 1 == normBlockStart || code.branchTargetIndex(i) == normBlockStart)
        }.singleOrNull() ?: return@mapNotNull null
        val contIndex = code.branchTargetIndex(gateIndex) ?: return@mapNotNull null
        if (contIndex <= parseIndex || contIndex >= code.size) return@mapNotNull null

        val reads = (code.basicBlockStart(gateIndex) until gateIndex).mapNotNull { i ->
            val ins = code[i]
            val r = ins as? TwoRegisterInstruction ?: return@mapNotNull null
            val f = ins.getReference<FieldReference>() ?: return@mapNotNull null
            if (ins.opcode == Opcode.IGET_OBJECT && f.type == STRING_DESCRIPTOR) Triple(i, r, f) else null
        }
        val expandedRead = reads.singleOrNull { it.second.registerA == expandedReg } ?: return@mapNotNull null
        val baseRead = reads.singleOrNull {
            it.second.registerA != expandedReg &&
                it.second.registerB == expandedRead.second.registerB &&
                it.third.definingClass == expandedRead.third.definingClass
        } ?: return@mapNotNull null
        if (baseRead.third.toString() == expandedRead.third.toString()) return@mapNotNull null

        val selectedReg = baseRead.second.registerA
        val consumer = code[contIndex]
        val consumerRef = consumer.getReference<MethodReference>() ?: return@mapNotNull null
        if (consumer.opcode != Opcode.INVOKE_STATIC ||
            consumerRef.definingClass != owner ||
            consumerRef.parameterTypes.firstOrNull()?.toString() != STRING_DESCRIPTOR ||
            consumerRef.returnType != STRING_DESCRIPTOR ||
            consumer.registersUsed.firstOrNull() != selectedReg
        ) return@mapNotNull null

        InlinedUrlPickerSite(gateIndex, selectedReg, expandedReg, contIndex)
    }.distinctBy(InlinedUrlPickerSite::gateIndex)
}

private fun List<Instruction>.instructionOffsets(): Pair<IntArray, Map<Int, Int>> {
    val offsets = IntArray(size)
    val indexByOffset = mutableMapOf<Int, Int>()
    var codeOffset = 0
    forEachIndexed { idx, ins ->
        offsets[idx] = codeOffset
        indexByOffset[codeOffset] = idx
        codeOffset += ins.codeUnits
    }
    return offsets to indexByOffset
}

private fun List<Instruction>.branchTargetIndex(index: Int): Int? {
    val (offsets, map) = instructionOffsets()
    val branch = getOrNull(index) as? OffsetInstruction ?: return null
    return map[offsets[index] + branch.codeOffset]
}

private fun List<Instruction>.basicBlockStart(index: Int): Int {
    val (offsets, map) = instructionOffsets()
    val leaders = mutableSetOf(0)
    forEachIndexed { idx, ins ->
        (ins as? OffsetInstruction)?.let { map[offsets[idx] + it.codeOffset]?.let(leaders::add) }
        if (ins.opcode in BASIC_BLOCK_BOUNDARY_OPCODES && idx + 1 < size) leaders.add(idx + 1)
    }
    var start = index
    while (start > 0 && start !in leaders) start--
    return start
}

private fun BytecodePatchContext.patchCardNavigation(
    cardUrlActionType: String,
    contextualPostType: String,
) {
    val match = Fingerprint(
        parameters = listOf(OBJECT_DESCRIPTOR),
        returnType = OBJECT_DESCRIPTOR,
        filters = listOf(
            instanceOf(cardUrlActionType),
            fieldAccess(opcode = Opcode.IGET_OBJECT, type = STRING_DESCRIPTOR),
            methodCall(opcode = Opcode.INVOKE_STATIC, definingClass = "Lcom/x/navigation/", returnType = STRING_DESCRIPTOR),
            methodCall(opcode = Opcode.INVOKE_INTERFACE, name = "getId", parameters = emptyList(), returnType = "L"),
            fieldAccess(opcode = Opcode.IGET_WIDE, type = "J"),
            methodCall(
                definingClass = "Lcom/x/urt/items/post/",
                parameters = listOf(STRING_DESCRIPTOR, "J", "L", STRING_DESCRIPTOR),
                returnType = "L",
            ),
        ),
    ).requireSingle("inlined card navigation callback")

    val code = match.method.instructions.toList()
    val readIdx = match.instructionMatches[1].index
    val read = code[readIdx] as? TwoRegisterInstruction
        ?: throw PatchException("NewX: Open canonical URLs: card URL read missing registers")
    val urlField = code[readIdx].getReference<FieldReference>()
    if (urlField?.definingClass != cardUrlActionType || urlField.type != STRING_DESCRIPTOR) {
        throw PatchException("NewX: Open canonical URLs: unexpected card URL field $urlField")
    }
    val urlReg = read.registerA
    val navIdx = match.instructionMatches[2].index
    if (code[navIdx].registersUsed.firstOrNull() != urlReg) {
        throw PatchException("NewX: Open canonical URLs: card nav call does not consume v$urlReg")
    }
    val getIdIdx = match.instructionMatches[3].index
    val getIdRecv = code[getIdIdx].registersUsed.singleOrNull()
        ?: throw PatchException("NewX: Open canonical URLs: card getId receiver not unique")
    val postReg = ((navIdx + 1) until getIdIdx).mapNotNull { i ->
        val ins = code[i]
        val r = ins as? TwoRegisterInstruction ?: return@mapNotNull null
        val f = ins.getReference<FieldReference>() ?: return@mapNotNull null
        r.registerB.takeIf {
            ins.opcode == Opcode.IGET_OBJECT &&
                r.registerA == getIdRecv &&
                f.definingClass == contextualPostType &&
                f.type.startsWith("L")
        }
    }.distinct().singleOrNull()
        ?: throw PatchException("NewX: Open canonical URLs: card contextual post register not unique")

    if (postReg !in 0..15 || urlReg !in 0..15) {
        throw PatchException("NewX: Open canonical URLs: card resolver requires 4-bit registers")
    }
    match.method.addInstructionsAtControlFlowLabel(
        navIdx,
        """
            invoke-static { v$postReg, v$urlReg }, $RESOLVE_CARD_URL
            move-result-object v$urlReg
        """,
    )
}
