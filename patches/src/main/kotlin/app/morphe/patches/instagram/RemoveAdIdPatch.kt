/*
 * Copyright 2026 HushGram contributors
 * https://github.com/SysAdminDoc/HushGram (GPL-3.0, commit b7498a4, v0.0.26).
 * Modified for Flyboy Patches: standalone manifest patch removing ad ID & attribution permissions.
 */
package app.morphe.patches.instagram

import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.resourcePatch
import org.w3c.dom.Document
import org.w3c.dom.Element

private val AD_PERMISSIONS = listOf(
    "com.google.android.gms.permission.AD_ID",
    "android.permission.ACCESS_ADSERVICES_AD_ID",
    "android.permission.ACCESS_ADSERVICES_ATTRIBUTION",
)

private val REQUEST_TAGS = listOf("uses-permission", "uses-permission-sdk-23")

private fun removeAdPermissions(manifest: Document) {
    val requests = REQUEST_TAGS.flatMap { tag ->
        manifest.getElementsByTagName(tag).let { list -> (0 until list.length).map { list.item(it) as Element } }
    }
    val byName = AD_PERMISSIONS.associateWith { name -> requests.filter { it.getAttribute("android:name") == name } }
    val missing = byName.filterValues { it.isEmpty() }.keys
    if (missing.isNotEmpty()) {
        throw PatchException("Remove the advertising ID: AndroidManifest.xml doesn't ask for ${missing.joinToString()}")
    }
    byName.values.flatten().forEach { it.parentNode.removeChild(it) }
}

private val removeInstagramAdPermissionsPatch = resourcePatch {
    execute {
        document("AndroidManifest.xml").use(::removeAdPermissions)
    }
}

@Suppress("unused")
val removeInstagramAdIdPatch = bytecodePatch(
    name = "Remove the advertising ID",
    description = "Stops Instagram from reading your phone's advertising ID or reporting ad attribution. " +
        "Experimental and untested on device.",
    default = false,
) {
    dependsOn(removeInstagramAdPermissionsPatch)
    compatibleWith(InstagramCompatibility.INSTAGRAM)
}
