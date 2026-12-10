# Facebook Marketplace only: where the code came from

Everything under `patches/.../patches/facebook/`, `extensions/facebook/.../navigation/`, and the
three util files below is ported from
[Hushfacebook](https://github.com/SysAdminDoc/Hushfacebook) (GPL-3.0), read at commit
`0451ad45ef97e1aff68f558dd0a0a5c4a96f521e` (2026-11-01, `main`, v0.20.0 targets Facebook
585.0.0.47.54). Paths match upstream so a later upstream fix can be diffed and pulled in.
Files keep upstream's header; where Flyboy changed one, a "Modified for Flyboy Patches" line says so.

| File here | Upstream path | Changes |
|---|---|---|
| `patches/shared/compat/AppCompatibilities.kt` | same | none |
| `facebook/navigation/tabbar/TabBarAnchors.kt`, `TabBarFilterPatch.kt` | same | none |
| `facebook/navigation/starttab/StartTabAnchors.kt` | same | `MAIN_TAB_ACTIVITY` imported from `misc/extension` |
| `facebook/navigation/starttab/OpenOnChosenTabPatch.kt` | same | no settings, Feeds tab hooks removed, not user-selectable |
| `facebook/misc/extension/ExtensionSupport.kt` | same | `returnEarly` from the patcher; `MAIN_TAB_ACTIVITY` and `declaredInHierarchy` moved in from `misc/settings/SettingsPatch.kt` |
| `facebook/shared/MobileConfigReads.kt`, `Redex.kt` | same | none |
| `facebook/search/BranchTarget.kt` | `search/MetaAiSearchAnchors.kt` (one function) | split out |
| `facebook/feed/HoldsString.kt` | `feed/Recommendations.kt` (one function) | split out |
| `util/RegisterLiveness.kt`, `util/PatchContracts.kt` | same | none |
| `util/SuperclassChain.kt` | `util/BytecodeUtils.kt` (one function) | split out |
| `facebook/navigation/marketplaceonly/MarketplaceOnlyPatch.kt` | same | no switch, no settings or prefetch dependencies |
| extension `navigation/FacebookTabs.java`, `StartTab.java` | same | none |
| extension `navigation/StartTabRoute.java` | same | no settings, always Marketplace, Feeds/Reels/Hide tabs code removed |
| extension `navigation/MarketplaceOnly.java`, `TabBarFilter.java` | same | always on, one mode, no settings state |
| `facebook/misc/resignedtrust/RestoreTrustPatch.kt` | same | no settings, not user-selectable, no Messenger link test or Instagram/Threads hand-off |
| `facebook/misc/resignedtrust/FbnsSignersPatch.kt` | same | no settings-patch refusal check |
| `facebook/misc/resignedtrust/Fingerprints.kt` | same | family scope filter fingerprint removed |
| `facebook/misc/extension/PartialTargets.kt` | same | none (`patchLog` only) |
| extension `misc/FacebookSignature.java` | same | same-key Meta family caller rule and hook counter removed |
| `facebook/ads/prefetch/BlockAdPrefetchPatch.kt`, `facebook/ads/telemetry/BlockAdTelemetryPatch.kt` | same | no settings switch, not user-selectable |
| `facebook/shared/Neuter.kt` | same | `returnEarly` from the patcher |
| `facebook/notifications/BlockPromotionalNotificationsPatch.kt`, `NotificationAnchors.kt` | same | no settings patch; the hook asks `NotificationFilter`; not user-selectable |
| `facebook/misc/extension/FacebookExtensionPatch.kt` (rewritten) | same | merges the extension and calls `FlyboyEntry.onApplicationCreate` |
| `facebook/settings/FlyboySettingsPatch.kt` | `misc/settings/SettingsPatch.kt` (hook sites only) | written here |
| extension `settings/FlyboyEntry.java`, `FlyboySettings.java` | `settings/SettingsEntry.java` (shortcut idea only) | written here |
| extension `notifications/NotificationFilter.java` | `notifications/NotificationKinds.java` (push kinds list) | written here |
| extension `shim/*` | written here | stand-ins for Hushfacebook's logger and hook status |

Not ported: the settings screen, "Install beside Meta's apps" (not needed with no Facebook or
Messenger app installed beside it), the feed prefetch guard, and every other Hushfacebook patch.
