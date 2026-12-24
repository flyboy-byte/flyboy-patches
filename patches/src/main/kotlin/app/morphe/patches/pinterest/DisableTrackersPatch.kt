/*
 * Copyright 2026 browzomje
 * https://github.com/browzomje/browzomje-patches (GPL-3.0, commit 1f8e480).
 * Modified for Flyboy Patches: default off until tested on device.
 */
package app.morphe.patches.pinterest

import app.morphe.patcher.patch.resourcePatch
import org.w3c.dom.Element

private val METADATA_TO_REMOVE = setOf(
    "com.google.android.gms.ads.APPLICATION_ID",
    "com.google.android.gms.ads.flag.NATIVE_AD_DEBUGGER_ENABLED",
    "com.google.android.gms.ads.flag.DISABLE_CRASH_REPORTING",
    "com.bugsnag.android.API_KEY",
)

private val FIREBASE_FLAGS = mapOf(
    "firebase_analytics_collection_deactivated" to "true",
    "firebase_crashlytics_collection_enabled" to "false",
    "firebase_performance_collection_deactivated" to "true",
    "google_analytics_adid_collection_enabled" to "false",
)

private val ANALYTICS_CONSENT_FLAGS = setOf(
    "google_analytics_default_allow_analytics_storage",
    "google_analytics_default_allow_ad_storage",
    "google_analytics_default_allow_ad_user_data",
    "google_analytics_default_allow_ad_personalization_signals",
)

@Suppress("unused")
val disablePinterestTrackersPatch = resourcePatch(
    name = "Disable third-party trackers",
    description = "Disables AdMob, Bugsnag, Firebase Analytics/Crashlytics/Perf, Privacy Sandbox, and AD_ID permission while keeping push notifications working.",
    default = false,
) {
    compatibleWith(PinterestCompatibility.PINTEREST)

    execute {
        document("AndroidManifest.xml").use { document ->
            val root = document.documentElement
            val application = document.getElementsByTagName("application").item(0) as Element

            val metas = application.getElementsByTagName("meta-data")
            for (i in metas.length - 1 downTo 0) {
                val meta = metas.item(i) as Element
                if (meta.getAttribute("android:name") in METADATA_TO_REMOVE) meta.parentNode.removeChild(meta)
            }

            val permissions = root.getElementsByTagName("uses-permission")
            for (i in permissions.length - 1 downTo 0) {
                val permission = permissions.item(i) as Element
                if (permission.getAttribute("android:name") == "com.google.android.gms.permission.AD_ID") {
                    permission.parentNode.removeChild(permission)
                }
            }

            val properties = application.getElementsByTagName("property")
            for (i in properties.length - 1 downTo 0) {
                val property = properties.item(i) as Element
                if (property.getAttribute("android:name") == "android.adservices.AD_SERVICES_CONFIG") {
                    property.parentNode.removeChild(property)
                }
            }

            val declared = mutableSetOf<String>()
            val remaining = application.getElementsByTagName("meta-data")
            for (i in 0 until remaining.length) {
                val meta = remaining.item(i) as Element
                when (val name = meta.getAttribute("android:name")) {
                    in FIREBASE_FLAGS.keys -> {
                        meta.setAttribute("android:value", FIREBASE_FLAGS.getValue(name))
                        declared += name
                    }
                    in ANALYTICS_CONSENT_FLAGS -> meta.setAttribute("android:value", "false")
                }
            }

            for ((name, value) in FIREBASE_FLAGS) {
                if (name in declared) continue
                val meta = document.createElement("meta-data")
                meta.setAttribute("android:name", name)
                meta.setAttribute("android:value", value)
                application.appendChild(meta)
            }
        }
    }
}
