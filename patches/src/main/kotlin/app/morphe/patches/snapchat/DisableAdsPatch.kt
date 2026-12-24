/*
 * Copyright 2026 josselinonduty
 * https://github.com/josselinonduty/morphe-patches (GPL-3.0).
 * Modified for Flyboy Patches: standalone always-on-when-selected ad & telemetry blocking.
 */
package app.morphe.patches.snapchat

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.methodCall
import app.morphe.patcher.patch.resourcePatch
import com.android.tools.smali.dexlib2.AccessFlags

private const val SINGLE = "Lio/reactivex/rxjava3/core/Single;"
private const val SINGLE_JUST = "Lio/reactivex/rxjava3/internal/operators/single/SingleJust;"

private object AdEnabledGateFingerprint : Fingerprint(
    returnType = "Z",
    parameters = listOf("L", "L"),
    strings = listOf("Ads:Gate:isAdEnabled"),
)

private object BlizzardUploadFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC),
    returnType = SINGLE,
    parameters = listOf("L"),
    custom = { _, classDef -> AccessFlags.ABSTRACT.isSet(classDef.accessFlags) },
    filters = listOf(
        methodCall(definingClass = "Ljava/util/Set;", name = "isEmpty"),
        methodCall(
            definingClass = "Lio/reactivex/rxjava3/internal/operators/observable/ObservableFlatMapSingle;",
            name = "<init>",
        ),
    ),
)

private object ChatFeedAdRequestFingerprint : Fingerprint(
    name = "buildAdRequest",
    returnType = "V",
    parameters = listOf(
        "Lcom/snapchat/client/messaging/BuildAdRequestCallback;",
        "Lcom/snapchat/client/messaging/BuildAdRequestMetadata;",
    ),
    custom = { _, classDef -> !AccessFlags.ABSTRACT.isSet(classDef.accessFlags) },
)

private val removeAdIdPermissionsPatch = resourcePatch {
    compatibleWith(SNAPCHAT)
    execute {
        document("AndroidManifest.xml").use {
            it.removeUsesPermissions(
                setOf("com.google.android.gms.permission.AD_ID", "android.permission.ACCESS_ADSERVICES_AD_ID"),
            )
        }
    }
}

@Suppress("unused")
val disableSnapchatAdsPatch = snapBytecodePatch(
    name = "Disable ads",
    description = "Blocks Snapchat ads, Blizzard analytics uploads, and removes advertising ID permissions.",
) {
    dependsOn(removeAdIdPermissionsPatch)

    execute {
        AdEnabledGateFingerprint.method.prependSnap(
            """
                const/4 v0, 0x0
                return v0
            """,
        )

        ChatFeedAdRequestFingerprint.method.prependSnap(
            """
                sget-object v0, Lcom/snapchat/client/messaging/CallbackStatus;->NOTFOUND:Lcom/snapchat/client/messaging/CallbackStatus;
                invoke-virtual {p1, v0}, Lcom/snapchat/client/messaging/BuildAdRequestCallback;->onError(Lcom/snapchat/client/messaging/CallbackStatus;)V
                return-void
            """,
        )

        BlizzardUploadFingerprint.method.prependSnap(
            """
                new-instance v0, $SINGLE_JUST
                invoke-direct {v0, p1}, $SINGLE_JUST-><init>(Ljava/lang/Object;)V
                return-object v0
            """,
        )
    }
}
